package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.fidelidade.carteira.CsvDeLancamentos.Linha;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Origem;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo;

/** Formato do CSV dos lancamentos, sem banco. */
class CsvDeLancamentosTest {

    static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");
    static final Instant ONZE_HORAS = Instant.parse("2026-10-05T14:00:00Z");

    @Test
    void arquivoComBomCabecalhoEUmaLinhaPorLancamento() {
        String csv = CsvDeLancamentos.gerar(List.of(credito(), ajuste("Cortesia")), SAO_PAULO);
        assertTrue(csv.startsWith("﻿Data;Cliente;Tipo;Origem;Pontos;Saldo depois;Serviço;"));
        String[] linhas = csv.substring(1).split("\r\n");
        assertEquals(3, linhas.length);
        assertTrue(csv.endsWith("\r\n"));
    }

    @Test
    void creditoDeAtendimentoNaHoraLocal() {
        assertEquals(List.of("05/10/2026 11:00", "Joana", "Crédito", "Atendimento", "20", "20", "Corte",
                        "05/10/2026 10:00", "1", "04/11/2026 11:00", "", ""),
                CsvDeLancamentos.campos(credito(), SAO_PAULO));
    }

    @Test
    void ajusteComPontosNegativosEAutor() {
        assertEquals(List.of("05/10/2026 11:00", "Joana", "Débito", "Ajuste", "-8", "12", "", "", "", "", "Marta",
                "Troca"), CsvDeLancamentos.campos(ajuste("Troca"), SAO_PAULO));
    }

    @Test
    void campoComSeparadorAspasOuQuebraVaiEntreAspas() {
        assertEquals("\"Corte; barba\"", CsvDeLancamentos.aspas("Corte; barba"));
        assertEquals("\"Disse \"\"oi\"\"\"", CsvDeLancamentos.aspas("Disse \"oi\""));
        assertEquals("\"linha 1\nlinha 2\"", CsvDeLancamentos.aspas("linha 1\nlinha 2"));
        assertEquals("simples", CsvDeLancamentos.aspas("simples"));
    }

    @Test
    void textoQueLembraFormulaGanhaApostrofo() {
        assertEquals("'=SOMA(A1:A9)", CsvDeLancamentos.texto("=SOMA(A1:A9)"));
        assertEquals("'+5", CsvDeLancamentos.texto("+5"));
        assertEquals("'-5", CsvDeLancamentos.texto("-5"));
        assertEquals("'@cmd", CsvDeLancamentos.texto("@cmd"));
        assertEquals("Cortesia", CsvDeLancamentos.texto("Cortesia"));
        assertEquals("", CsvDeLancamentos.texto(null));
    }

    @Test
    void motivoComFormulaEPontoEVirgulaNaLinhaFinal() {
        String csv = CsvDeLancamentos.gerar(List.of(ajuste("=1+1; teste")), SAO_PAULO);
        assertTrue(csv.contains(";Marta;\"'=1+1; teste\"\r\n"), csv);
    }

    @Test
    void semLancamentosSoOCabecalho() {
        String csv = CsvDeLancamentos.gerar(List.of(), SAO_PAULO);
        assertEquals("﻿" + String.join(";", CsvDeLancamentos.CABECALHO) + "\r\n", csv);
    }

    @Test
    void dataNoFusoPedido() {
        assertEquals("05/10/2026 14:00", CsvDeLancamentos.data(ONZE_HORAS, ZoneId.of("UTC")));
        assertEquals("", CsvDeLancamentos.data(null, SAO_PAULO));
    }

    private static Linha credito() {
        return new Linha(ONZE_HORAS, "Joana", Tipo.CREDITO, Origem.ATENDIMENTO, 20, 20, "Corte",
                Instant.parse("2026-10-05T13:00:00Z"), 1, Instant.parse("2026-11-04T14:00:00Z"), null, null);
    }

    private static Linha ajuste(String motivo) {
        return new Linha(ONZE_HORAS, "Joana", Tipo.DEBITO, Origem.AJUSTE, -8, 12, null, null, null, null, "Marta",
                motivo);
    }
}
