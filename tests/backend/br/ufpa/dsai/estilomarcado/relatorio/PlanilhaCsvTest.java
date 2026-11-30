package br.ufpa.dsai.estilomarcado.relatorio;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

/** Formato do CSV exportado, sem banco. */
class PlanilhaCsvTest {

    @Test
    void cabecalhoELinhasSeparadosPorPontoEVirgulaEmCrlf() {
        var planilha = new PlanilhaCsv("Profissional", "Realizados", "Faltas").linha("Ana", 3L, 1L);
        assertEquals("Profissional;Realizados;Faltas\r\nAna;3;1\r\n", planilha.texto());
    }

    @Test
    void arquivoComecaComBomUtf8() {
        byte[] bytes = new PlanilhaCsv("Serviço").linha("Coloração").bytes();
        assertArrayEquals(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF}, Arrays.copyOf(bytes, 3));
        assertEquals("Serviço\r\nColoração\r\n",
                new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8));
    }

    @Test
    void textoComSeparadorAspasOuQuebraVaiEntreAspas() {
        assertEquals("\"Silva; Maria\"", PlanilhaCsv.celula("Silva; Maria"));
        assertEquals("\"Joao \"\"Jota\"\"\"", PlanilhaCsv.celula("Joao \"Jota\""));
        assertEquals("\"linha 1\nlinha 2\"", PlanilhaCsv.celula("linha 1\nlinha 2"));
        assertEquals("\"fim\r\"", PlanilhaCsv.celula("fim\r"));
        assertEquals("Ana Paula", PlanilhaCsv.celula("Ana Paula"));
    }

    @Test
    void textoQueParecaFormulaGanhaApostrofo() {
        assertEquals("'=1+1", PlanilhaCsv.celula("=1+1"));
        assertEquals("\"'=HYPERLINK(\"\"x\"\")\"", PlanilhaCsv.celula("=HYPERLINK(\"x\")"));
        assertEquals("'+5511999", PlanilhaCsv.celula("+5511999"));
        assertEquals("'-2", PlanilhaCsv.celula("-2"));
        assertEquals("'@soma", PlanilhaCsv.celula("@soma"));
        assertEquals("'\tTab", PlanilhaCsv.celula("\tTab"));
        assertEquals("a=b", PlanilhaCsv.celula("a=b"));
    }

    @Test
    void numerosNaoSaoTratadosComoFormula() {
        assertEquals("-3", PlanilhaCsv.celula(-3L));
        assertEquals("12", PlanilhaCsv.celula(12));
    }

    @Test
    void nuloViraCelulaVazia() {
        assertEquals("Ana;;1\r\n", new PlanilhaCsv("a", "b", "c").linha("Ana", null, 1L).texto().split("\r\n", 2)[1]);
    }

    @Test
    void datasNoFormatoBrasileiro() {
        assertEquals("05/10/2026", PlanilhaCsv.celula(LocalDate.of(2026, 10, 5)));
        assertEquals("05/10/2026 09:30", PlanilhaCsv.celula(LocalDateTime.of(2026, 10, 5, 9, 30)));
    }

    @Test
    void percentualComUmaCasaEVirgula() {
        assertEquals("87,5", PlanilhaCsv.percentual(new BigDecimal("0.8750")));
        assertEquals("66,7", PlanilhaCsv.percentual(new BigDecimal("0.6667")));
        assertEquals("100,0", PlanilhaCsv.percentual(new BigDecimal("1.0000")));
        assertEquals("0,0", PlanilhaCsv.percentual(new BigDecimal("0.0000")));
        assertEquals("", PlanilhaCsv.percentual(null));
    }

    @Test
    void linhaComNumeroErradoDeColunasEhRecusada() {
        var planilha = new PlanilhaCsv("a", "b");
        assertThrows(IllegalArgumentException.class, () -> planilha.linha("so uma"));
        assertThrows(IllegalArgumentException.class, PlanilhaCsv::new);
    }
}
