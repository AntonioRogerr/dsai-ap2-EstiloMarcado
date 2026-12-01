package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.agendamento.model.AtendimentoStatus;
import br.ufpa.dsai.estilomarcado.fidelidade.PontosCalculados.Motivo;
import br.ufpa.dsai.estilomarcado.fidelidade.PontosDoAtendimento;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.PontosLancadosDoAtendimento.Lancado;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.PontosLancadosDoAtendimento.Situacao;

/** Situacao de um atendimento na carteira a partir do calculo e dos lancamentos, sem banco. */
class SituacaoDosPontosTest {

    static final Instant AGORA = Instant.parse("2026-10-05T14:00:00Z");

    @Test
    void creditoAtivoECreditado() {
        List<Lancado> lancados = List.of(lancado(Tipo.CREDITO, 20));
        assertEquals(Situacao.CREDITADO, PontosLancadosDoAtendimento.situacao(previstos(AtendimentoStatus.REALIZADO, 20), lancados));
        assertEquals(20, PontosLancadosDoAtendimento.creditado(lancados));
    }

    @Test
    void creditoEstornadoEEstornadoMesmoComOCalculoPositivo() {
        List<Lancado> lancados = List.of(lancado(Tipo.CREDITO, 20), lancado(Tipo.ESTORNO, -20));
        assertEquals(Situacao.ESTORNADO,
                PontosLancadosDoAtendimento.situacao(previstos(AtendimentoStatus.NAO_COMPARECEU, 0), lancados));
        assertEquals(0, PontosLancadosDoAtendimento.creditado(lancados));
    }

    @Test
    void creditadoDeNovoDepoisDoEstornoVoltaACreditado() {
        List<Lancado> lancados = List.of(lancado(Tipo.CREDITO, 20), lancado(Tipo.ESTORNO, -20),
                lancado(Tipo.CREDITO, 20));
        assertEquals(Situacao.CREDITADO,
                PontosLancadosDoAtendimento.situacao(previstos(AtendimentoStatus.REALIZADO, 20), lancados));
        assertEquals(20, PontosLancadosDoAtendimento.creditado(lancados));
    }

    @Test
    void realizadoComPontosESemLancamentoAguarda() {
        assertEquals(Situacao.AGUARDANDO,
                PontosLancadosDoAtendimento.situacao(previstos(AtendimentoStatus.REALIZADO, 20), List.of()));
    }

    @Test
    void semPontosOuNaoRealizadoNaoAguardaNada() {
        assertEquals(Situacao.SEM_CREDITO,
                PontosLancadosDoAtendimento.situacao(previstos(AtendimentoStatus.REALIZADO, 0), List.of()));
        assertEquals(Situacao.SEM_CREDITO,
                PontosLancadosDoAtendimento.situacao(previstos(AtendimentoStatus.AGENDADO, 0), List.of()));
        assertEquals(0, PontosLancadosDoAtendimento.creditado(List.of()));
    }

    private static PontosDoAtendimento previstos(AtendimentoStatus status, long total) {
        return new PontosDoAtendimento(1L, status, AGORA, total > 0 ? 1 : null,
                total > 0 ? Motivo.PONTUADO : Motivo.SEM_PONTOS, total, total, false, List.of());
    }

    private static Lancado lancado(Tipo tipo, long pontos) {
        return new Lancado(1L, tipo, pontos, AGORA, 1);
    }
}
