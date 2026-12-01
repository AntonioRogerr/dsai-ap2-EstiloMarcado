package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.agendamento.model.AtendimentoStatus;
import br.ufpa.dsai.estilomarcado.fidelidade.PontosDoAtendimento;
import br.ufpa.dsai.estilomarcado.fidelidade.PontosDoAtendimentoService;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo;

/**
 * Pontos de um atendimento: o que a regra preve e o que de fato foi lancado
 * na carteira (credito e estornos). O acesso e o mesmo dos pontos previstos.
 */
@Service
public class PontosLancadosDoAtendimento {

    /**
     * Situacao do atendimento na carteira.
     * <ul>
     * <li>{@code CREDITADO}: tem credito ativo;</li>
     * <li>{@code ESTORNADO}: foi creditado e todo credito foi estornado;</li>
     * <li>{@code AGUARDANDO}: realizado e com pontos previstos, mas ainda sem credito (o reprocessamento acerta);</li>
     * <li>{@code SEM_CREDITO}: nada a creditar.</li>
     * </ul>
     */
    public enum Situacao { CREDITADO, ESTORNADO, AGUARDANDO, SEM_CREDITO }

    public record Lancado(Long id, Tipo tipo, long pontos, Instant ocorridoEm, Integer versao) {}

    /** @param creditado pontos do credito ativo, ou zero */
    public record Resposta(PontosDoAtendimento previstos, Situacao situacao, long creditado,
                           List<Lancado> lancamentos) {}

    private final PontosDoAtendimentoService previstos;
    private final LancamentoDePontosRepository lancamentos;

    public PontosLancadosDoAtendimento(PontosDoAtendimentoService previstos,
                                       LancamentoDePontosRepository lancamentos) {
        this.previstos = previstos;
        this.lancamentos = lancamentos;
    }

    @Transactional(readOnly = true)
    public Resposta consultar(Long atendimentoId) {
        PontosDoAtendimento calculo = previstos.previstos(atendimentoId);
        List<Lancado> lancados = lancamentos.findByAtendimentoIdOrderByIdAsc(atendimentoId).stream()
                .map(l -> new Lancado(l.getId(), l.getTipo(), l.getPontos(), l.getOcorridoEm(),
                        l.getVersaoRegra() == null ? null : l.getVersaoRegra().getNumero()))
                .toList();
        return new Resposta(calculo, situacao(calculo, lancados), creditado(lancados), lancados);
    }

    /** Pontos do credito ativo: a soma com sinal de creditos e estornos, que nunca passa de um credito. */
    static long creditado(List<Lancado> lancados) {
        return Math.max(0, lancados.stream().mapToLong(Lancado::pontos).sum());
    }

    static Situacao situacao(PontosDoAtendimento calculo, List<Lancado> lancados) {
        if (creditado(lancados) > 0) {
            return Situacao.CREDITADO;
        }
        if (!lancados.isEmpty()) {
            return Situacao.ESTORNADO;
        }
        return calculo.status() == AtendimentoStatus.REALIZADO && calculo.total() > 0
                ? Situacao.AGUARDANDO : Situacao.SEM_CREDITO;
    }
}
