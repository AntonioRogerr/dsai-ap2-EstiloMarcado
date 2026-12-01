package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Acerta os atendimentos que ficaram fora de sincronia com a carteira, por
 * exemplo quando o credito depois do commit do registro falhou. Olha so os
 * registros dos ultimos 7 dias; cada atendimento e sincronizado numa
 * transacao propria, entao um erro nao impede os outros.
 */
@Component
public class ReprocessamentoDePontos {

    static final Duration JANELA = Duration.ofDays(7);
    static final int LOTE = 500;

    private static final Logger LOG = LoggerFactory.getLogger(ReprocessamentoDePontos.class);

    private final LancamentoDePontosRepository lancamentos;
    private final PontosDosAtendimentos pontos;
    private final Clock clock;

    public ReprocessamentoDePontos(LancamentoDePontosRepository lancamentos, PontosDosAtendimentos pontos,
                                   Clock clock) {
        this.lancamentos = lancamentos;
        this.pontos = pontos;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.fidelidade.reprocessamento.intervalo-ms:3600000}",
            initialDelayString = "${app.fidelidade.reprocessamento.atraso-inicial-ms:300000}")
    public void agendado() {
        int acertados = reprocessar();
        if (acertados > 0) {
            LOG.info("reprocessamento de pontos acertou {} atendimento(s)", acertados);
        }
    }

    /** Sincroniza os atendimentos fora de sincronia e devolve quantos mudaram a carteira. */
    public int reprocessar() {
        List<Long> ids = lancamentos.foraDeSincronia(clock.instant().minus(JANELA), LOTE);
        int acertados = 0;
        for (Long id : ids) {
            try {
                PontosDosAtendimentos.Resultado resultado = pontos.sincronizar(id, null);
                if (resultado == PontosDosAtendimentos.Resultado.CREDITADO
                        || resultado == PontosDosAtendimentos.Resultado.ESTORNADO) {
                    acertados++;
                }
            } catch (RuntimeException erro) {
                LOG.warn("atendimento {} continua fora de sincronia com a carteira", id, erro);
            }
        }
        return acertados;
    }
}
