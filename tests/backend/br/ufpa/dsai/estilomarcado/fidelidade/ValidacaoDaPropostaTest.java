package br.ufpa.dsai.estilomarcado.fidelidade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.fidelidade.PropostaDeRegra.BonusProposto;

/** Limites, faixa, pausa, bonus e inicio da vigencia de uma proposta. */
class ValidacaoDaPropostaTest {

    static final Instant AGORA = Instant.parse("2026-11-30T15:20:30.750Z");

    static PropostaDeRegra proposta(Boolean ativo, Integer porAtendimento, Integer porFaixa, String faixa,
                                    Integer limite, List<BonusProposto> bonus) {
        return new PropostaDeRegra(null, ativo, porAtendimento, porFaixa,
                faixa == null ? null : new BigDecimal(faixa), limite, bonus, null);
    }

    static void recusa(PropostaDeRegra proposta, String trecho) {
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> ValidacaoDaProposta.regra(proposta));
        assertTrue(erro.getMessage().contains(trecho), erro.getMessage());
    }

    @Test
    void propostaCompletaViraARegra() {
        RegraDeFidelidade regra = ValidacaoDaProposta.regra(proposta(null, 10, 1, "10", 200,
                List.of(new BonusProposto(4L, null, 5), new BonusProposto(4L, 9L, 15))));
        assertEquals(new RegraDeFidelidade(true, 10, 1, new BigDecimal("10.00"), 200,
                List.of(new RegraDeFidelidade.Bonus(4L, null, 5), new RegraDeFidelidade.Bonus(4L, 9L, 15))), regra);
    }

    @Test
    void camposAusentesValemZeroEProgramaAtivo() {
        RegraDeFidelidade regra = ValidacaoDaProposta.regra(proposta(null, 10, null, null, null, null));
        assertEquals(new RegraDeFidelidade(true, 10, 0, null, null, List.of()), regra);
    }

    @Test
    void soBonusTambemEUmaRegra() {
        RegraDeFidelidade regra = ValidacaoDaProposta.regra(proposta(true, 0, 0, null, null,
                List.of(new BonusProposto(4L, null, 5))));
        assertEquals(1, regra.bonus().size());
    }

    @Test
    void regraAtivaQueNaoDaPontosERecusada() {
        recusa(proposta(true, 0, 0, null, null, List.of()), "precisa dar pontos");
        recusa(proposta(true, null, null, null, 100, null), "precisa dar pontos");
    }

    @Test
    void pausaValidaNaoTemNada() {
        assertEquals(RegraDeFidelidade.pausa(), ValidacaoDaProposta.regra(proposta(false, null, 0, null, null, null)));
    }

    @Test
    void pausaComQualquerPontoERecusada() {
        recusa(proposta(false, 10, 0, null, null, null), "pausa");
        recusa(proposta(false, 0, 1, "10", null, null), "pausa");
        recusa(proposta(false, 0, 0, "10", null, null), "pausa");
        recusa(proposta(false, 0, 0, null, 50, null), "pausa");
        recusa(proposta(false, 0, 0, null, null, List.of(new BonusProposto(4L, null, 5))), "pausa");
    }

    @Test
    void pontosForaDosLimites() {
        recusa(proposta(true, -1, 0, null, null, null), "pontosPorAtendimento");
        recusa(proposta(true, 10_001, 0, null, null, null), "pontosPorAtendimento");
        recusa(proposta(true, 0, 10_001, "1", null, null), "pontosPorFaixa");
        recusa(proposta(true, 0, -2, "1", null, null), "pontosPorFaixa");
        ValidacaoDaProposta.regra(proposta(true, 10_000, 10_000, "0.01", null, null));
    }

    @Test
    void faixaPrecisaDeValorEValorPrecisaDeFaixa() {
        recusa(proposta(true, 0, 5, null, null, null), "valorDaFaixa obrigatorio");
        recusa(proposta(true, 10, 0, "10", null, null), "so pode ser informado");
    }

    @Test
    void valorDaFaixaForaDoIntervaloOuComMaisDeDuasCasas() {
        recusa(proposta(true, 0, 5, "0", null, null), "valorDaFaixa");
        recusa(proposta(true, 0, 5, "-10", null, null), "valorDaFaixa");
        recusa(proposta(true, 0, 5, "100000.01", null, null), "valorDaFaixa");
        recusa(proposta(true, 0, 5, "9.999", null, null), "valorDaFaixa");
        assertEquals(new BigDecimal("100000.00"),
                ValidacaoDaProposta.regra(proposta(true, 0, 5, "100000", null, null)).valorDaFaixa());
    }

    @Test
    void limiteForaDoIntervalo() {
        recusa(proposta(true, 10, 0, null, 0, null), "limitePorAtendimento");
        recusa(proposta(true, 10, 0, null, 100_001, null), "limitePorAtendimento");
        assertEquals(100_000, ValidacaoDaProposta.regra(proposta(true, 10, 0, null, 100_000, null))
                .limitePorAtendimento());
    }

    @Test
    void bonusPrecisaDeServicoEPontos() {
        recusa(proposta(true, 0, 0, null, null, List.of(new BonusProposto(null, 9L, 5))), "servicoId");
        recusa(proposta(true, 0, 0, null, null, List.of(new BonusProposto(4L, null, null))), "pontos do bonus");
        recusa(proposta(true, 0, 0, null, null, List.of(new BonusProposto(4L, null, 0))), "pontos do bonus");
        recusa(proposta(true, 0, 0, null, null, List.of(new BonusProposto(4L, null, 10_001))), "pontos do bonus");
        List<BonusProposto> comNulo = new ArrayList<>();
        comNulo.add(null);
        recusa(proposta(true, 10, 0, null, null, comNulo), "servicoId");
    }

    @Test
    void bonusRepetidoParaOMesmoAlvo() {
        recusa(proposta(true, 0, 0, null, null,
                List.of(new BonusProposto(4L, null, 5), new BonusProposto(4L, null, 6))), "repetido para o servico 4");
        recusa(proposta(true, 0, 0, null, null,
                List.of(new BonusProposto(4L, 9L, 5), new BonusProposto(4L, 9L, 6))), "e a variacao 9");
    }

    @Test
    void cinquentaBonusPassamECinquentaEUmNao() {
        List<BonusProposto> bonus = new ArrayList<>();
        for (long servico = 1; servico <= 50; servico++) {
            bonus.add(new BonusProposto(servico, null, 1));
        }
        assertEquals(50, ValidacaoDaProposta.regra(proposta(true, 0, 0, null, null, bonus)).bonus().size());
        bonus.add(new BonusProposto(51L, null, 1));
        recusa(proposta(true, 0, 0, null, null, bonus), "no maximo 50");
    }

    @Test
    void semInicioComecaAgoraEmSegundosInteiros() {
        assertEquals(Instant.parse("2026-11-30T15:20:30Z"), ValidacaoDaProposta.inicio(null, AGORA));
    }

    @Test
    void inicioNoMesmoSegundoDeAgoraEAceito() {
        assertEquals(Instant.parse("2026-11-30T15:20:30Z"),
                ValidacaoDaProposta.inicio(Instant.parse("2026-11-30T15:20:30.100Z"), AGORA));
    }

    @Test
    void inicioNoPassadoERecusado() {
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> ValidacaoDaProposta.inicio(Instant.parse("2026-11-30T15:20:29Z"), AGORA));
        assertTrue(erro.getMessage().contains("passado"));
    }

    @Test
    void inicioAteUmAnoAFrente() {
        Instant umAno = Instant.parse("2027-11-30T15:20:30Z");
        assertEquals(umAno, ValidacaoDaProposta.inicio(umAno, AGORA));
        assertThrows(IllegalArgumentException.class,
                () -> ValidacaoDaProposta.inicio(umAno.plusSeconds(1), AGORA));
    }

    @Test
    void motivoAparadoVazioViraNuloEMuitoLongoERecusado() {
        assertEquals("lancamento", ValidacaoDaProposta.motivo("  lancamento "));
        assertNull(ValidacaoDaProposta.motivo("   "));
        assertEquals(500, ValidacaoDaProposta.motivo("a".repeat(500)).length());
        assertThrows(IllegalArgumentException.class, () -> ValidacaoDaProposta.motivo("a".repeat(501)));
    }
}
