package br.ufpa.dsai.estilomarcado.fidelidade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.fidelidade.ComparacaoDeVersoes.BonusMudado;
import br.ufpa.dsai.estilomarcado.fidelidade.ComparacaoDeVersoes.Comparacao;
import br.ufpa.dsai.estilomarcado.fidelidade.ComparacaoDeVersoes.Mudanca;
import br.ufpa.dsai.estilomarcado.fidelidade.LinhaDoTempo.Situacao;
import br.ufpa.dsai.estilomarcado.fidelidade.VersaoDeRegraResponse.BonusResponse;

/** Campos e bonus que mudam de uma versao para outra. */
class ComparacaoDeVersoesTest {

    static final BonusResponse CORTE = new BonusResponse(4L, "Corte", null, null, null, null, 5);
    static final BonusResponse DEGRADE = new BonusResponse(4L, "Corte", 9L, "Degrade", null, null, 15);
    static final BonusResponse CABELO = new BonusResponse(null, null, null, null, 2L, "Cabelo", 3);

    static VersaoDeRegraResponse versao(int numero, boolean ativo, int porAtendimento, int porFaixa, String faixa,
                                        Integer limite, List<BonusResponse> bonus) {
        return new VersaoDeRegraResponse(numero, Situacao.VIGENTE, Instant.parse("2026-10-01T12:00:00Z"), null,
                ativo, porAtendimento, porFaixa, faixa == null ? null : new BigDecimal(faixa), limite, bonus, null,
                "Ana", Instant.parse("2026-10-01T12:00:00Z"), null, null);
    }

    @Test
    void versaoComparadaComElaMesmaNaoMuda() {
        VersaoDeRegraResponse v1 = versao(1, true, 10, 1, "10.00", 200, List.of(CORTE, DEGRADE, CABELO));
        Comparacao comparacao = ComparacaoDeVersoes.comparar(v1, v1);
        assertEquals(1, comparacao.de());
        assertEquals(1, comparacao.para());
        assertTrue(comparacao.campos().isEmpty());
        assertTrue(comparacao.bonus().isEmpty());
    }

    @Test
    void camposQueMudaramNaOrdemDaRegra() {
        Comparacao comparacao = ComparacaoDeVersoes.comparar(
                versao(1, true, 10, 0, null, null, List.of()),
                versao(2, true, 20, 1, "10.00", 200, List.of()));
        assertEquals(List.of(
                new Mudanca("pontosPorAtendimento", 10, 20),
                new Mudanca("pontosPorFaixa", 0, 1),
                new Mudanca("valorDaFaixa", null, new BigDecimal("10.00")),
                new Mudanca("limitePorAtendimento", null, 200)), comparacao.campos());
    }

    @Test
    void valorDaFaixaComEscalaDiferenteNaoEMudanca() {
        Comparacao comparacao = ComparacaoDeVersoes.comparar(
                versao(1, true, 0, 1, "10.0", null, List.of()), versao(2, true, 0, 1, "10.00", null, List.of()));
        assertTrue(comparacao.campos().isEmpty());
    }

    @Test
    void pausaMudaOProgramaEZeraOsPontos() {
        Comparacao comparacao = ComparacaoDeVersoes.comparar(
                versao(1, true, 10, 0, null, null, List.of(CORTE)), versao(2, false, 0, 0, null, null, List.of()));
        assertEquals(List.of(new Mudanca("programaAtivo", true, false), new Mudanca("pontosPorAtendimento", 10, 0)),
                comparacao.campos());
        assertEquals(List.of(new BonusMudado("Corte", 4L, null, null, 5, null)), comparacao.bonus());
    }

    @Test
    void bonusIncluidoRemovidoEAlteradoEmOrdemAlfabetica() {
        BonusResponse degradeMaior = new BonusResponse(4L, "Corte", 9L, "Degrade", null, null, 20);
        Comparacao comparacao = ComparacaoDeVersoes.comparar(
                versao(1, true, 10, 0, null, null, List.of(CORTE, DEGRADE)),
                versao(2, true, 10, 0, null, null, List.of(degradeMaior, CABELO)));
        assertTrue(comparacao.campos().isEmpty());
        assertEquals(List.of(
                new BonusMudado("Categoria Cabelo", null, null, 2L, null, 3),
                new BonusMudado("Corte", 4L, null, null, 5, null),
                new BonusMudado("Corte - Degrade", 4L, 9L, null, 15, 20)), comparacao.bonus());
    }

    @Test
    void bonusComOsMesmosPontosNaoAparece() {
        Comparacao comparacao = ComparacaoDeVersoes.comparar(
                versao(1, true, 10, 0, null, null, List.of(CORTE, CABELO)),
                versao(2, true, 10, 0, null, null, List.of(CABELO, CORTE)));
        assertTrue(comparacao.bonus().isEmpty());
    }

    @Test
    void servicoECategoriaComOMesmoIdSaoAlvosDiferentes() {
        BonusResponse servicoDois = new BonusResponse(2L, "Escova", null, null, null, null, 3);
        Comparacao comparacao = ComparacaoDeVersoes.comparar(
                versao(1, true, 10, 0, null, null, List.of(servicoDois)),
                versao(2, true, 10, 0, null, null, List.of(CABELO)));
        assertEquals(2, comparacao.bonus().size());
    }

    @Test
    void nomeDoAlvoUsaOsNomesGravadosNaVersaoMaisNova() {
        BonusResponse renomeado = new BonusResponse(4L, "Corte masculino", null, null, null, null, 8);
        Comparacao comparacao = ComparacaoDeVersoes.comparar(
                versao(1, true, 10, 0, null, null, List.of(CORTE)), versao(2, true, 10, 0, null, null, List.of(renomeado)));
        assertEquals("Corte masculino", comparacao.bonus().get(0).alvo());
    }

    @Test
    void ordemInversaTrocaAntesEDepois() {
        Comparacao comparacao = ComparacaoDeVersoes.comparar(
                versao(2, true, 20, 0, null, null, List.of()), versao(1, true, 10, 0, null, null, List.of(CORTE)));
        assertEquals(2, comparacao.de());
        assertEquals(List.of(new Mudanca("pontosPorAtendimento", 20, 10)), comparacao.campos());
        assertEquals(List.of(new BonusMudado("Corte", 4L, null, null, null, 5)), comparacao.bonus());
    }
}
