package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Expira os lotes vencidos que ainda tem pontos: um lancamento EXPIRACAO por
 * lote, com o que restava. Cada lote expira numa transacao propria, com a
 * carteira travada, e so se continuar vencido e com pontos depois da trava;
 * assim um lote nunca expira duas vezes, mesmo com duas execucoes juntas.
 */
@Component
public class ExpiracaoDePontos {

    static final int LOTE = 500;

    private static final Logger LOG = LoggerFactory.getLogger(ExpiracaoDePontos.class);

    private final LoteDePontosRepository lotes;
    private final CarteiraDePontosRepository carteiras;
    private final MovimentacaoDePontos movimentacao;
    private final TransactionTemplate transacao;
    private final Clock clock;

    public ExpiracaoDePontos(LoteDePontosRepository lotes, CarteiraDePontosRepository carteiras,
                             MovimentacaoDePontos movimentacao, PlatformTransactionManager transacoes, Clock clock) {
        this.lotes = lotes;
        this.carteiras = carteiras;
        this.movimentacao = movimentacao;
        this.transacao = new TransactionTemplate(transacoes);
        this.transacao.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    @Scheduled(cron = "${app.fidelidade.expiracao.cron:0 15 3 * * *}")
    public void agendada() {
        int expirados = expirar();
        if (expirados > 0) {
            LOG.info("{} lote(s) de pontos expirados", expirados);
        }
    }

    /** Expira tudo o que venceu ate agora e devolve quantos lotes expiraram. */
    public int expirar() {
        Instant agora = clock.instant();
        Set<Long> comFalha = new HashSet<>();
        int expirados = 0;
        while (true) {
            List<Long> vencidos = lotes.vencidos(agora, Limit.of(LOTE + comFalha.size())).stream()
                    .filter(id -> !comFalha.contains(id))
                    .toList();
            if (vencidos.isEmpty()) {
                return expirados;
            }
            for (Long id : vencidos) {
                try {
                    if (Boolean.TRUE.equals(transacao.execute(status -> expirarLote(id, agora)))) {
                        expirados++;
                    }
                } catch (RuntimeException erro) {
                    comFalha.add(id);
                    LOG.warn("lote de pontos {} nao expirou; tenta de novo na proxima execucao", id, erro);
                }
            }
        }
    }

    private boolean expirarLote(Long id, Instant agora) {
        Long carteiraId = lotes.carteiraDoLote(id).orElse(null);
        if (carteiraId == null) {
            return false;
        }
        CarteiraDePontos carteira = carteiras.travarPorId(carteiraId).orElseThrow();
        LoteDePontos lote = lotes.findById(id).orElseThrow();
        if (lote.getRestante() == 0 || !lote.vencidoEm(agora)) {
            return false;
        }
        movimentacao.lancar(carteira, Movimento.expiracao(lote));
        return true;
    }
}
