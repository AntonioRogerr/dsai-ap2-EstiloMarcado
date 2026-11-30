package br.ufpa.dsai.estilomarcado.relatorio;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

/** Taxas de comparecimento, de faltas e cobertura do registro, sem banco. */
class IndicadoresTest {

    @Test
    void taxasConsideramSoOsAtendimentosComResultado() {
        // 3 realizados e 1 falta; pendentes, futuros e cancelados nao entram nas taxas.
        Indicadores linha = Indicadores.de(3, 1, 4, 7, 2);
        assertEquals(new BigDecimal("0.7500"), linha.taxaComparecimento());
        assertEquals(new BigDecimal("0.2500"), linha.taxaFaltas());
        assertEquals(4, linha.registrados());
        assertEquals(17, linha.total());
    }

    @Test
    void coberturaMostraQuantoDoQueJaComecouFoiRegistrado() {
        Indicadores linha = Indicadores.de(3, 1, 4, 7, 2);
        assertEquals(new BigDecimal("0.5000"), linha.coberturaRegistro());
        assertEquals(new BigDecimal("1.0000"), Indicadores.de(2, 0, 0, 5, 0).coberturaRegistro());
    }

    @Test
    void semRegistroAsTaxasSaoNulasENaoZero() {
        Indicadores soPendentes = Indicadores.de(0, 0, 3, 0, 0);
        assertNull(soPendentes.taxaComparecimento());
        assertNull(soPendentes.taxaFaltas());
        assertEquals(new BigDecimal("0.0000"), soPendentes.coberturaRegistro());
        assertNull(Indicadores.ZERO.coberturaRegistro());
    }

    @Test
    void soFaltasDaTaxaDeComparecimentoZero() {
        Indicadores linha = Indicadores.de(0, 2, 0, 0, 0);
        assertEquals(new BigDecimal("0.0000"), linha.taxaComparecimento());
        assertEquals(new BigDecimal("1.0000"), linha.taxaFaltas());
    }

    @Test
    void arredondaMeioParaCimaComQuatroCasas() {
        // 2/3 = 0,66666... e 1/3 = 0,33333...; 1/8 = 0,125 exato.
        Indicadores linha = Indicadores.de(2, 1, 0, 0, 0);
        assertEquals(new BigDecimal("0.6667"), linha.taxaComparecimento());
        assertEquals(new BigDecimal("0.3333"), linha.taxaFaltas());
        assertEquals(new BigDecimal("0.1250"), Indicadores.fracao(1, 8));
        assertEquals(new BigDecimal("0.0001"), Indicadores.fracao(1, 15000));
    }

    @Test
    void somarRecalculaAsTaxasEmVezDeSomarPercentuais() {
        // 1/1 = 100% e 0/3 = 0%: a media simples daria 50%, o certo e 1/4.
        Indicadores soma = Indicadores.de(1, 0, 0, 0, 0).somar(Indicadores.de(0, 3, 1, 2, 1));
        assertEquals(Indicadores.de(1, 3, 1, 2, 1), soma);
        assertEquals(new BigDecimal("0.2500"), soma.taxaComparecimento());
    }

    @Test
    void zeroENeutroNaSoma() {
        Indicadores linha = Indicadores.de(5, 2, 1, 0, 3);
        assertEquals(linha, Indicadores.ZERO.somar(linha));
        assertEquals(linha, linha.somar(Indicadores.ZERO));
    }
}
