package br.ufpa.dsai.estilomarcado.relatorio;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.relatorio.PeriodoDoRelatorio.Faixa;

/** Validacao do periodo e divisao em faixas, sem banco. */
class PeriodoDoRelatorioTest {

    private static final LocalDate PRIMEIRO_DE_OUTUBRO = LocalDate.of(2026, 10, 1);

    @Test
    void aceitaUmUnicoDia() {
        var periodo = new PeriodoDoRelatorio(PRIMEIRO_DE_OUTUBRO, PRIMEIRO_DE_OUTUBRO);
        assertEquals(List.of(new Faixa(PRIMEIRO_DE_OUTUBRO, PRIMEIRO_DE_OUTUBRO)), periodo.faixas(Agrupamento.DIA));
    }

    @Test
    void recusaPeriodoInvertido() {
        var erro = assertThrows(IllegalArgumentException.class,
                () -> new PeriodoDoRelatorio(PRIMEIRO_DE_OUTUBRO, PRIMEIRO_DE_OUTUBRO.minusDays(1)));
        assertTrue(erro.getMessage().contains("anterior ou igual"));
    }

    @Test
    void recusaPeriodoSemData() {
        assertThrows(IllegalArgumentException.class, () -> new PeriodoDoRelatorio(null, PRIMEIRO_DE_OUTUBRO));
        assertThrows(IllegalArgumentException.class, () -> new PeriodoDoRelatorio(PRIMEIRO_DE_OUTUBRO, null));
    }

    @Test
    void aceitaAte366DiasERecusaODiaSeguinte() {
        LocalDate fim = PRIMEIRO_DE_OUTUBRO.plusDays(365);
        assertDoesNotThrow(() -> new PeriodoDoRelatorio(PRIMEIRO_DE_OUTUBRO, fim));
        var erro = assertThrows(IllegalArgumentException.class,
                () -> new PeriodoDoRelatorio(PRIMEIRO_DE_OUTUBRO, fim.plusDays(1)));
        assertEquals("periodo de ate 366 dias", erro.getMessage());
    }

    @Test
    void faixasDiariasCobremTodosOsDiasMesmoSemAtendimento() {
        var faixas = new PeriodoDoRelatorio(PRIMEIRO_DE_OUTUBRO, LocalDate.of(2026, 10, 7)).faixas(Agrupamento.DIA);
        assertEquals(7, faixas.size());
        assertEquals(LocalDate.of(2026, 10, 7), faixas.get(6).inicio());
    }

    @Test
    void semanasVaoDeSegundaADomingoCortadasPeloPeriodo() {
        // 01/10/2026 e quinta; 20/10/2026 e terca.
        var faixas = new PeriodoDoRelatorio(PRIMEIRO_DE_OUTUBRO, LocalDate.of(2026, 10, 20)).faixas(Agrupamento.SEMANA);
        assertEquals(List.of(
                new Faixa(PRIMEIRO_DE_OUTUBRO, LocalDate.of(2026, 10, 4)),
                new Faixa(LocalDate.of(2026, 10, 5), LocalDate.of(2026, 10, 11)),
                new Faixa(LocalDate.of(2026, 10, 12), LocalDate.of(2026, 10, 18)),
                new Faixa(LocalDate.of(2026, 10, 19), LocalDate.of(2026, 10, 20))), faixas);
    }

    @Test
    void mesesRespeitamOTamanhoDeCadaMesEAViradaDeAno() {
        var faixas = new PeriodoDoRelatorio(LocalDate.of(2026, 11, 15), LocalDate.of(2027, 2, 10))
                .faixas(Agrupamento.MES);
        assertEquals(List.of(
                new Faixa(LocalDate.of(2026, 11, 15), LocalDate.of(2026, 11, 30)),
                new Faixa(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)),
                new Faixa(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31)),
                new Faixa(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 10))), faixas);
    }

    @Test
    void fevereiroBissextoTerminaNoDia29() {
        var faixas = new PeriodoDoRelatorio(LocalDate.of(2028, 2, 1), LocalDate.of(2028, 3, 1)).faixas(Agrupamento.MES);
        assertEquals(LocalDate.of(2028, 2, 29), faixas.get(0).fim());
        assertEquals(new Faixa(LocalDate.of(2028, 3, 1), LocalDate.of(2028, 3, 1)), faixas.get(1));
    }

    @Test
    void periodoAnteriorTemOMesmoTamanhoETerminaNaVespera() {
        var outubro = new PeriodoDoRelatorio(PRIMEIRO_DE_OUTUBRO, LocalDate.of(2026, 10, 31));
        assertEquals(31, outubro.dias());
        assertEquals(new PeriodoDoRelatorio(LocalDate.of(2026, 8, 31), LocalDate.of(2026, 9, 30)), outubro.anterior());
        var umDia = new PeriodoDoRelatorio(PRIMEIRO_DE_OUTUBRO, PRIMEIRO_DE_OUTUBRO);
        assertEquals(new PeriodoDoRelatorio(LocalDate.of(2026, 9, 30), LocalDate.of(2026, 9, 30)), umDia.anterior());
    }

    @Test
    void anteriorDoMaiorPeriodoAindaEValido() {
        var ano = new PeriodoDoRelatorio(LocalDate.of(2028, 1, 1), LocalDate.of(2028, 12, 31));
        assertEquals(366, ano.dias());
        assertEquals(LocalDate.of(2026, 12, 31), ano.anterior().de());
        assertEquals(LocalDate.of(2027, 12, 31), ano.anterior().ate());
        assertEquals(366, ano.anterior().dias());
    }

    @Test
    void faixaSabeQuaisDiasContem() {
        var faixa = new Faixa(LocalDate.of(2026, 10, 5), LocalDate.of(2026, 10, 11));
        assertTrue(faixa.contem(LocalDate.of(2026, 10, 5)));
        assertTrue(faixa.contem(LocalDate.of(2026, 10, 11)));
        assertFalse(faixa.contem(LocalDate.of(2026, 10, 4)));
        assertFalse(faixa.contem(LocalDate.of(2026, 10, 12)));
    }

    @Test
    void agrupamentoAceitaParametroEmQualquerCaixaEUsaDiaPorPadrao() {
        assertEquals(Agrupamento.DIA, Agrupamento.doParametro(null));
        assertEquals(Agrupamento.DIA, Agrupamento.doParametro(" "));
        assertEquals(Agrupamento.SEMANA, Agrupamento.doParametro("semana"));
        assertEquals(Agrupamento.MES, Agrupamento.doParametro(" Mes "));
        var erro = assertThrows(IllegalArgumentException.class, () -> Agrupamento.doParametro("ANO"));
        assertTrue(erro.getMessage().contains("DIA, SEMANA ou MES"));
    }
}
