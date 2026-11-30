package br.ufpa.dsai.estilomarcado.fidelidade;

import static br.ufpa.dsai.estilomarcado.fidelidade.CalculoDePontosTest.BARBA;
import static br.ufpa.dsai.estilomarcado.fidelidade.CalculoDePontosTest.CORTE;
import static br.ufpa.dsai.estilomarcado.fidelidade.CalculoDePontosTest.DEGRADE;
import static br.ufpa.dsai.estilomarcado.fidelidade.CalculoDePontosTest.regra;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.fidelidade.CalculoDePontos.Atendido;
import br.ufpa.dsai.estilomarcado.fidelidade.PontosCalculados.Linha;
import br.ufpa.dsai.estilomarcado.fidelidade.PontosCalculados.TipoDeLinha;
import br.ufpa.dsai.estilomarcado.fidelidade.RegraDeFidelidade.Bonus;

/** Bonus por categoria e a precedencia variacao, servico, categoria. */
class BonusPorCategoriaTest {

    static final long CABELO = 100L;
    static final long ROSTO = 200L;
    static final BigDecimal PRECO = new BigDecimal("50.00");

    static Atendido corteDeCabelo(Long variacao) {
        return new Atendido(true, CORTE, variacao, CABELO, PRECO);
    }

    @Test
    void bonusDaCategoriaValeParaQualquerServicoDela() {
        RegraDeFidelidade regra = regra(0, 0, null, null, Bonus.daCategoria(CABELO, 4));
        PontosCalculados pontos = CalculoDePontos.calcular(regra, corteDeCabelo(null));
        assertEquals(4, pontos.total());
        assertEquals(List.of(new Linha(TipoDeLinha.BONUS_CATEGORIA, 1, 4)), pontos.linhas());
        assertEquals(4, CalculoDePontos.calcular(regra, new Atendido(true, BARBA, null, CABELO, PRECO)).total());
    }

    @Test
    void outraCategoriaOuServicoSemCategoriaNaoRecebe() {
        RegraDeFidelidade regra = regra(0, 0, null, null, Bonus.daCategoria(CABELO, 4));
        assertEquals(0, CalculoDePontos.calcular(regra, new Atendido(true, BARBA, null, ROSTO, PRECO)).total());
        assertEquals(0, CalculoDePontos.calcular(regra, new Atendido(true, BARBA, null, PRECO)).total());
    }

    @Test
    void bonusDoServicoVenceODaCategoria() {
        RegraDeFidelidade regra = regra(0, 0, null, null, Bonus.daCategoria(CABELO, 4), new Bonus(CORTE, null, 7));
        PontosCalculados pontos = CalculoDePontos.calcular(regra, corteDeCabelo(null));
        assertEquals(List.of(new Linha(TipoDeLinha.BONUS_SERVICO, 1, 7)), pontos.linhas());
    }

    @Test
    void bonusDaVariacaoVenceOsOutrosDois() {
        RegraDeFidelidade regra = regra(0, 0, null, null, Bonus.daCategoria(CABELO, 4), new Bonus(CORTE, null, 7),
                new Bonus(CORTE, DEGRADE, 15));
        assertEquals(List.of(new Linha(TipoDeLinha.BONUS_VARIACAO, 1, 15)),
                CalculoDePontos.calcular(regra, corteDeCabelo(DEGRADE)).linhas());
    }

    @Test
    void variacaoSemBonusProprioNemDoServicoCaiNaCategoria() {
        RegraDeFidelidade regra = regra(10, 0, null, null, Bonus.daCategoria(CABELO, 4),
                new Bonus(BARBA, null, 7));
        PontosCalculados pontos = CalculoDePontos.calcular(regra, corteDeCabelo(DEGRADE));
        assertEquals(14, pontos.total());
        assertEquals(TipoDeLinha.BONUS_CATEGORIA, pontos.linhas().get(1).tipo());
    }

    @Test
    void atendimentoSemServicoAindaRecebeOBonusDaCategoria() {
        RegraDeFidelidade regra = regra(0, 0, null, null, Bonus.daCategoria(CABELO, 4));
        assertEquals(4, CalculoDePontos.calcular(regra, new Atendido(true, null, null, CABELO, PRECO)).total());
    }

    @Test
    void bonusDaCategoriaEntraNoTeto() {
        RegraDeFidelidade regra = regra(10, 0, null, 12, Bonus.daCategoria(CABELO, 4));
        PontosCalculados pontos = CalculoDePontos.calcular(regra, corteDeCabelo(null));
        assertEquals(12, pontos.total());
        assertEquals(14, pontos.bruto());
        assertTrue(pontos.tetoAplicado());
    }

    @Test
    void tiposDoBonus() {
        assertTrue(Bonus.daCategoria(CABELO, 1).daCategoria());
        assertFalse(Bonus.daCategoria(CABELO, 1).daVariacao());
        assertFalse(new Bonus(CORTE, DEGRADE, 1).daCategoria());
        assertEquals(new Bonus(CORTE, null, null, 3), new Bonus(CORTE, null, 3));
    }
}
