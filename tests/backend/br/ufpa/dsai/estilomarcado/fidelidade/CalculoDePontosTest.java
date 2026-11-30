package br.ufpa.dsai.estilomarcado.fidelidade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.fidelidade.CalculoDePontos.Atendido;
import br.ufpa.dsai.estilomarcado.fidelidade.PontosCalculados.Linha;
import br.ufpa.dsai.estilomarcado.fidelidade.PontosCalculados.Motivo;
import br.ufpa.dsai.estilomarcado.fidelidade.PontosCalculados.TipoDeLinha;
import br.ufpa.dsai.estilomarcado.fidelidade.RegraDeFidelidade.Bonus;

/** Um teste por tipo de regra e pelos casos em que nada e pontuado. */
class CalculoDePontosTest {

    static final long CORTE = 1L;
    static final long BARBA = 2L;
    static final long DEGRADE = 10L;
    static final long SOCIAL = 11L;

    static Atendido corte(String preco) {
        return new Atendido(true, CORTE, null, new BigDecimal(preco));
    }

    static RegraDeFidelidade regra(int porAtendimento, int porFaixa, String faixa, Integer limite, Bonus... bonus) {
        return new RegraDeFidelidade(true, porAtendimento, porFaixa, faixa == null ? null : new BigDecimal(faixa),
                limite, List.of(bonus));
    }

    @Test
    void porAtendimentoDaPontosFixosQualquerQueSejaOPreco() {
        RegraDeFidelidade dez = regra(10, 0, null, null);
        for (String preco : new String[] {"0.00", "35.00", "250.00"}) {
            PontosCalculados pontos = CalculoDePontos.calcular(dez, corte(preco));
            assertEquals(Motivo.PONTUADO, pontos.motivo());
            assertEquals(10, pontos.total());
            assertEquals(List.of(new Linha(TipoDeLinha.ATENDIMENTO, 1, 10)), pontos.linhas());
        }
    }

    @Test
    void porValorContaSoFaixasCompletas() {
        RegraDeFidelidade cincoACadaDez = regra(0, 5, "10.00", null);
        PontosCalculados pontos = CalculoDePontos.calcular(cincoACadaDez, corte("59.90"));
        assertEquals(25, pontos.total());
        assertEquals(List.of(new Linha(TipoDeLinha.VALOR, 5, 25)), pontos.linhas());
        assertEquals(30, CalculoDePontos.calcular(cincoACadaDez, corte("60.00")).total());
    }

    @Test
    void porValorAbaixoDeUmaFaixaNaoPontua() {
        PontosCalculados pontos = CalculoDePontos.calcular(regra(0, 5, "10.00", null), corte("9.99"));
        assertEquals(Motivo.SEM_PONTOS, pontos.motivo());
        assertEquals(0, pontos.total());
        assertTrue(pontos.linhas().isEmpty());
    }

    @Test
    void bonusDoServicoValeParaQualquerAtendimentoDoServico() {
        RegraDeFidelidade bonus = regra(0, 0, null, null, new Bonus(CORTE, null, 7));
        PontosCalculados pontos = CalculoDePontos.calcular(bonus, corte("50.00"));
        assertEquals(7, pontos.total());
        assertEquals(List.of(new Linha(TipoDeLinha.BONUS_SERVICO, 1, 7)), pontos.linhas());
        assertEquals(7, CalculoDePontos.calcular(bonus,
                new Atendido(true, CORTE, DEGRADE, new BigDecimal("50.00"))).total());
    }

    @Test
    void bonusDoServicoNaoValeParaOutroServico() {
        RegraDeFidelidade bonus = regra(0, 0, null, null, new Bonus(CORTE, null, 7));
        PontosCalculados pontos = CalculoDePontos.calcular(bonus,
                new Atendido(true, BARBA, null, new BigDecimal("30.00")));
        assertEquals(Motivo.SEM_PONTOS, pontos.motivo());
        assertEquals(0, pontos.total());
    }

    @Test
    void bonusDaVariacaoValeSoParaAVariacao() {
        RegraDeFidelidade bonus = regra(0, 0, null, null, new Bonus(CORTE, DEGRADE, 15));
        PontosCalculados degrade = CalculoDePontos.calcular(bonus,
                new Atendido(true, CORTE, DEGRADE, new BigDecimal("60.00")));
        assertEquals(15, degrade.total());
        assertEquals(List.of(new Linha(TipoDeLinha.BONUS_VARIACAO, 1, 15)), degrade.linhas());
        assertEquals(0, CalculoDePontos.calcular(bonus,
                new Atendido(true, CORTE, SOCIAL, new BigDecimal("60.00"))).total());
        assertEquals(0, CalculoDePontos.calcular(bonus, corte("60.00")).total());
    }

    @Test
    void atendimentoNaoRealizadoNaoPontua() {
        PontosCalculados pontos = CalculoDePontos.calcular(regra(10, 1, "1.00", null, new Bonus(CORTE, null, 7)),
                new Atendido(false, CORTE, null, new BigDecimal("100.00")));
        assertEquals(Motivo.NAO_REALIZADO, pontos.motivo());
        assertEquals(0, pontos.total());
        assertTrue(pontos.linhas().isEmpty());
    }

    @Test
    void semRegraVigenteNaoPontua() {
        PontosCalculados pontos = CalculoDePontos.calcular(null, corte("100.00"));
        assertEquals(Motivo.SEM_REGRA, pontos.motivo());
        assertEquals(0, pontos.total());
    }

    @Test
    void pausaNaoPontua() {
        PontosCalculados pontos = CalculoDePontos.calcular(RegraDeFidelidade.pausa(), corte("100.00"));
        assertEquals(Motivo.PROGRAMA_PAUSADO, pontos.motivo());
        assertEquals(0, pontos.total());
        assertFalse(pontos.tetoAplicado());
    }

    @Test
    void naoRealizadoPrevaleceSobreFaltaDeRegra() {
        assertEquals(Motivo.NAO_REALIZADO, CalculoDePontos.calcular(null,
                new Atendido(false, CORTE, null, BigDecimal.TEN)).motivo());
    }
}
