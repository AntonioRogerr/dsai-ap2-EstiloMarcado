package br.ufpa.dsai.estilomarcado.fidelidade;

import static br.ufpa.dsai.estilomarcado.fidelidade.CalculoDePontosTest.BARBA;
import static br.ufpa.dsai.estilomarcado.fidelidade.CalculoDePontosTest.CORTE;
import static br.ufpa.dsai.estilomarcado.fidelidade.CalculoDePontosTest.DEGRADE;
import static br.ufpa.dsai.estilomarcado.fidelidade.CalculoDePontosTest.SOCIAL;
import static br.ufpa.dsai.estilomarcado.fidelidade.CalculoDePontosTest.corte;
import static br.ufpa.dsai.estilomarcado.fidelidade.CalculoDePontosTest.regra;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import br.ufpa.dsai.estilomarcado.fidelidade.CalculoDePontos.Atendido;
import br.ufpa.dsai.estilomarcado.fidelidade.PontosCalculados.Linha;
import br.ufpa.dsai.estilomarcado.fidelidade.PontosCalculados.Motivo;
import br.ufpa.dsai.estilomarcado.fidelidade.PontosCalculados.TipoDeLinha;
import br.ufpa.dsai.estilomarcado.fidelidade.RegraDeFidelidade.Bonus;

/** Soma das linhas, precedencia dos bonus, teto e arredondamento das faixas. */
class CombinacaoDePontosTest {

    /** 10 por atendimento, 1 a cada R$ 10, bonus de 5 no corte e de 15 no degrade. */
    static final RegraDeFidelidade COMPLETA = regra(10, 1, "10.00", null,
            new Bonus(CORTE, null, 5), new Bonus(CORTE, DEGRADE, 15));

    @Test
    void somaAtendimentoValorEBonusNaOrdemDasLinhas() {
        PontosCalculados pontos = CalculoDePontos.calcular(COMPLETA, corte("45.00"));
        assertEquals(19, pontos.total());
        assertEquals(19, pontos.bruto());
        assertEquals(List.of(new Linha(TipoDeLinha.ATENDIMENTO, 1, 10), new Linha(TipoDeLinha.VALOR, 4, 4),
                new Linha(TipoDeLinha.BONUS_SERVICO, 1, 5)), pontos.linhas());
    }

    @Test
    void bonusDaVariacaoSubstituiODoServicoSemSomar() {
        PontosCalculados pontos = CalculoDePontos.calcular(COMPLETA,
                new Atendido(true, CORTE, DEGRADE, new BigDecimal("60.00")));
        assertEquals(10 + 6 + 15, pontos.total());
        assertEquals(new Linha(TipoDeLinha.BONUS_VARIACAO, 1, 15), pontos.linhas().get(2));
        assertEquals(3, pontos.linhas().size());
    }

    @Test
    void variacaoSemBonusProprioRecebeOBonusDoServico() {
        PontosCalculados pontos = CalculoDePontos.calcular(COMPLETA,
                new Atendido(true, CORTE, SOCIAL, new BigDecimal("40.00")));
        assertEquals(10 + 4 + 5, pontos.total());
        assertEquals(TipoDeLinha.BONUS_SERVICO, pontos.linhas().get(2).tipo());
    }

    @Test
    void bonusDeVariacaoComMesmoIdEmOutroServicoNaoSeAplica() {
        RegraDeFidelidade regra = regra(0, 0, null, null, new Bonus(BARBA, DEGRADE, 15));
        assertEquals(0, CalculoDePontos.calcular(regra,
                new Atendido(true, CORTE, DEGRADE, new BigDecimal("60.00"))).total());
    }

    @Test
    void outroServicoGanhaSoAtendimentoEValor() {
        PontosCalculados pontos = CalculoDePontos.calcular(COMPLETA,
                new Atendido(true, BARBA, null, new BigDecimal("30.00")));
        assertEquals(13, pontos.total());
        assertEquals(List.of(TipoDeLinha.ATENDIMENTO, TipoDeLinha.VALOR),
                pontos.linhas().stream().map(Linha::tipo).toList());
    }

    @Test
    void tetoCortaOTotalEGuardaOBruto() {
        RegraDeFidelidade comTeto = regra(10, 1, "10.00", 50, new Bonus(CORTE, null, 5));
        PontosCalculados pontos = CalculoDePontos.calcular(comTeto, corte("400.00"));
        assertEquals(50, pontos.total());
        assertEquals(10 + 40 + 5, pontos.bruto());
        assertTrue(pontos.tetoAplicado());
        assertEquals(Motivo.PONTUADO, pontos.motivo());
        assertEquals(3, pontos.linhas().size());
    }

    @Test
    void tetoIgualASomaNaoContaComoAplicado() {
        RegraDeFidelidade comTeto = regra(10, 1, "10.00", 15);
        PontosCalculados pontos = CalculoDePontos.calcular(comTeto, corte("50.00"));
        assertEquals(15, pontos.total());
        assertFalse(pontos.tetoAplicado());
    }

    @Test
    void tetoAcimaDaSomaNaoMudaNada() {
        PontosCalculados pontos = CalculoDePontos.calcular(regra(10, 0, null, 1000), corte("50.00"));
        assertEquals(10, pontos.total());
        assertFalse(pontos.tetoAplicado());
    }

    @ParameterizedTest(name = "R$ {0} com faixa de R$ {1} = {2} faixas")
    @CsvSource({
            "59.90, 10.00, 5",
            "60.00, 10.00, 6",
            "0.01, 0.01, 1",
            "0.00, 10.00, 0",
            "9.99, 10.00, 0",
            "100.00, 33.33, 3",
            "99.99, 33.33, 3",
            "99.98, 33.33, 2",
            "1.00, 0.30, 3",
            "9999999999.99, 0.01, 999999999999"
    })
    void faixasCompletasArredondamParaBaixo(String preco, String faixa, long esperado) {
        assertEquals(esperado, CalculoDePontos.faixasCompletas(new BigDecimal(preco), new BigDecimal(faixa)));
    }

    @Test
    void semFaixaOuSemPrecoNaoHaFaixas() {
        assertEquals(0, CalculoDePontos.faixasCompletas(new BigDecimal("50.00"), null));
        assertEquals(0, CalculoDePontos.faixasCompletas(null, new BigDecimal("10.00")));
        assertEquals(0, CalculoDePontos.faixasCompletas(new BigDecimal("-5.00"), new BigDecimal("1.00")));
    }

    @Test
    void maiorPrecoPossivelComAMenorFaixaNaoEstouraOTotal() {
        RegraDeFidelidade maxima = regra(10000, 10000, "0.01", null);
        PontosCalculados pontos = CalculoDePontos.calcular(maxima, corte("9999999999.99"));
        assertEquals(10000 + 999_999_999_999L * 10000, pontos.total());
    }

    @Test
    void faixaSemPontosNaoGeraLinhaDeValor() {
        RegraDeFidelidade regra = new RegraDeFidelidade(true, 10, 0, new BigDecimal("10.00"), null, List.of());
        assertEquals(List.of(new Linha(TipoDeLinha.ATENDIMENTO, 1, 10)),
                CalculoDePontos.calcular(regra, corte("100.00")).linhas());
    }

    @Test
    void atendimentoSemServicoGanhaSoAsLinhasGerais() {
        PontosCalculados pontos = CalculoDePontos.calcular(COMPLETA,
                new Atendido(true, null, null, new BigDecimal("20.00")));
        assertEquals(12, pontos.total());
    }
}
