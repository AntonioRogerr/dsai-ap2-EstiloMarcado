package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Origem;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.PainelDePontos.Dia;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.PainelDePontos.Lancado;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.PainelDePontos.Movimento;

/** Soma do movimento do painel, no total e por dia local, sem banco. */
class PainelDePontosTest {

    static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");
    static final LocalDate DIA_5 = LocalDate.of(2026, 10, 5);

    @Test
    void somaCadaTipoEmPontosPositivosEOLiquidoComSinal() {
        Movimento movimento = PainelDePontos.somar(List.of(
                credito(20, 1L), credito(15, 2L), ajuste(Tipo.CREDITO, 5), ajuste(Tipo.DEBITO, -8),
                lancado(Tipo.ESTORNO, Origem.ATENDIMENTO, -20, 1L), lancado(Tipo.EXPIRACAO, Origem.VALIDADE, -3, null)));
        assertEquals(40, movimento.creditados());
        assertEquals(35, movimento.creditadosPorAtendimento());
        assertEquals(5, movimento.creditadosPorAjuste());
        assertEquals(8, movimento.debitados());
        assertEquals(20, movimento.estornados());
        assertEquals(3, movimento.expirados());
        assertEquals(9, movimento.liquido());
        assertEquals(6, movimento.lancamentos());
        assertEquals(2, movimento.atendimentosCreditados());
    }

    @Test
    void atendimentoCreditadoDeNovoContaUmaVez() {
        Movimento movimento = PainelDePontos.somar(List.of(credito(20, 1L),
                lancado(Tipo.ESTORNO, Origem.ATENDIMENTO, -20, 1L), credito(20, 1L)));
        assertEquals(1, movimento.atendimentosCreditados());
        assertEquals(40, movimento.creditados());
        assertEquals(20, movimento.liquido());
    }

    @Test
    void semLancamentosTudoZero() {
        assertEquals(Movimento.VAZIO, PainelDePontos.somar(List.of()));
    }

    @Test
    void cadaDiaDoPeriodoApareceMesmoSemLancamento() {
        List<Dia> dias = PainelDePontos.porDia(DIA_5, DIA_5.plusDays(2), SAO_PAULO,
                List.of(credito(20, 1L, "2026-10-06T15:00:00Z")));
        assertEquals(List.of(DIA_5, DIA_5.plusDays(1), DIA_5.plusDays(2)), dias.stream().map(Dia::data).toList());
        assertEquals(Movimento.VAZIO, dias.get(0).movimento());
        assertEquals(20, dias.get(1).movimento().creditados());
        assertEquals(Movimento.VAZIO, dias.get(2).movimento());
    }

    @Test
    void oDiaEODiaLocalDoInstanteNoFuso() {
        Lancado tardeDaNoite = credito(7, 1L, "2026-10-06T02:30:00Z");
        List<Dia> emSaoPaulo = PainelDePontos.porDia(DIA_5, DIA_5.plusDays(1), SAO_PAULO, List.of(tardeDaNoite));
        assertEquals(7, emSaoPaulo.get(0).movimento().creditados());
        List<Dia> emUtc = PainelDePontos.porDia(DIA_5, DIA_5.plusDays(1), ZoneId.of("UTC"), List.of(tardeDaNoite));
        assertEquals(7, emUtc.get(1).movimento().creditados());
    }

    @Test
    void lancamentoForaDoPeriodoNaoEntraNosDias() {
        List<Dia> dias = PainelDePontos.porDia(DIA_5, DIA_5, SAO_PAULO,
                List.of(credito(9, 1L, "2026-10-04T12:00:00Z"), credito(4, 2L, "2026-10-05T12:00:00Z")));
        assertEquals(1, dias.size());
        assertEquals(4, dias.get(0).movimento().creditados());
    }

    @Test
    void limitesVaoDaMeiaNoiteLocalAteAMeiaNoiteDoDiaSeguinteAoFim() {
        Instant[] limites = PainelDePontos.limites(DIA_5, DIA_5.plusDays(1), SAO_PAULO);
        assertEquals(Instant.parse("2026-10-05T03:00:00Z"), limites[0]);
        assertEquals(Instant.parse("2026-10-07T03:00:00Z"), limites[1]);
    }

    private static Lancado credito(long pontos, Long atendimento) {
        return credito(pontos, atendimento, "2026-10-05T15:00:00Z");
    }

    private static Lancado credito(long pontos, Long atendimento, String instante) {
        return new Lancado(Tipo.CREDITO, Origem.ATENDIMENTO, pontos, Instant.parse(instante), atendimento);
    }

    private static Lancado ajuste(Tipo tipo, long pontos) {
        return lancado(tipo, Origem.AJUSTE, pontos, null);
    }

    private static Lancado lancado(Tipo tipo, Origem origem, long pontos, Long atendimento) {
        return new Lancado(tipo, origem, pontos, Instant.parse("2026-10-05T15:00:00Z"), atendimento);
    }
}
