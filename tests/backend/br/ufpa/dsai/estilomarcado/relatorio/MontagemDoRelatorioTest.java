package br.ufpa.dsai.estilomarcado.relatorio;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.relatorio.MontagemDoRelatorio.Linha;
import br.ufpa.dsai.estilomarcado.relatorio.MontagemDoRelatorio.LinhaDoPeriodo;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoRepository.Celula;

/** Soma das celulas nas visoes do relatorio, sem banco. */
class MontagemDoRelatorioTest {

    private static final LocalDate QUINTA = LocalDate.of(2026, 10, 1);
    private static final LocalDate SEGUNDA = LocalDate.of(2026, 10, 5);
    private static final LocalDate TERCA = LocalDate.of(2026, 10, 6);

    private static final List<Celula> CELULAS = List.of(
            celula(SEGUNDA, 2, "Bruno", 10, "Corte", Indicadores.de(1, 1, 0, 0, 0)),
            celula(SEGUNDA, 1, "Ana", 10, "Corte", Indicadores.de(1, 0, 0, 0, 1)),
            celula(TERCA, 1, "Ana", 20, "Barba", Indicadores.de(0, 1, 1, 0, 0)),
            celula(TERCA, 2, "Bruno", 10, "Corte", Indicadores.de(2, 0, 0, 3, 0)));

    private final MontagemDoRelatorio montagem = new MontagemDoRelatorio(CELULAS);

    @Test
    void totalSomaTodasAsCelulas() {
        assertEquals(Indicadores.de(4, 2, 1, 3, 1), montagem.total());
    }

    @Test
    void semCelulasOTotalEZeroESemTaxa() {
        var vazia = new MontagemDoRelatorio(List.of());
        assertEquals(Indicadores.ZERO, vazia.total());
        assertNull(vazia.total().taxaComparecimento());
        assertEquals(List.of(), vazia.porProfissional());
    }

    @Test
    void porProfissionalSomaOsDiasEOrdenaPeloNome() {
        assertEquals(List.of(
                new Linha(1, "Ana", Indicadores.de(1, 1, 1, 0, 1)),
                new Linha(2, "Bruno", Indicadores.de(3, 1, 0, 3, 0))), montagem.porProfissional());
    }

    @Test
    void porServicoRecalculaATaxaDasContagensSomadas() {
        List<Linha> linhas = montagem.porServico();
        assertEquals(List.of("Barba", "Corte"), linhas.stream().map(Linha::nome).toList());
        Linha corte = linhas.get(1);
        assertEquals(Indicadores.de(4, 1, 0, 3, 1), corte.indicadores());
        assertEquals(new BigDecimal("0.8000"), corte.indicadores().taxaComparecimento());
    }

    @Test
    void ordemAlfabeticaIgnoraAcentoEMaiuscula() {
        var montagemComAcento = new MontagemDoRelatorio(List.of(
                celula(SEGUNDA, 3, "Érica", 10, "Corte", Indicadores.ZERO),
                celula(SEGUNDA, 4, "bianca", 10, "Corte", Indicadores.ZERO),
                celula(SEGUNDA, 5, "Davi", 10, "Corte", Indicadores.ZERO)));
        assertEquals(List.of("bianca", "Davi", "Érica"),
                montagemComAcento.porProfissional().stream().map(Linha::nome).toList());
    }

    @Test
    void homonimosFicamEmLinhasSeparadasPeloId() {
        var homonimos = new MontagemDoRelatorio(List.of(
                celula(SEGUNDA, 7, "Ana", 10, "Corte", Indicadores.de(1, 0, 0, 0, 0)),
                celula(SEGUNDA, 6, "Ana", 10, "Corte", Indicadores.de(0, 1, 0, 0, 0))));
        assertEquals(List.of(6L, 7L), homonimos.porProfissional().stream().map(Linha::id).toList());
    }

    @Test
    void porDiaIncluiDiasSemAtendimento() {
        List<LinhaDoPeriodo> dias = montagem.porPeriodo(new PeriodoDoRelatorio(QUINTA, TERCA), Agrupamento.DIA);
        assertEquals(6, dias.size());
        assertEquals(new LinhaDoPeriodo(QUINTA, QUINTA, Indicadores.ZERO), dias.get(0));
        assertEquals(Indicadores.de(2, 1, 0, 0, 1), dias.get(4).indicadores());
        assertEquals(Indicadores.de(2, 1, 1, 3, 0), dias.get(5).indicadores());
    }

    @Test
    void porSemanaJuntaSegundaETercaNaMesmaFaixa() {
        List<LinhaDoPeriodo> semanas = montagem.porPeriodo(new PeriodoDoRelatorio(QUINTA, TERCA), Agrupamento.SEMANA);
        assertEquals(List.of(
                new LinhaDoPeriodo(QUINTA, LocalDate.of(2026, 10, 4), Indicadores.ZERO),
                new LinhaDoPeriodo(SEGUNDA, TERCA, Indicadores.de(4, 2, 1, 3, 1))), semanas);
    }

    @Test
    void porMesSomaTudoNoMesmoMes() {
        List<LinhaDoPeriodo> meses = montagem.porPeriodo(
                new PeriodoDoRelatorio(QUINTA, LocalDate.of(2026, 11, 3)), Agrupamento.MES);
        assertEquals(2, meses.size());
        assertEquals(montagem.total(), meses.get(0).indicadores());
        assertEquals(new LinhaDoPeriodo(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 3), Indicadores.ZERO),
                meses.get(1));
    }

    @Test
    void celulaForaDoPeriodoNaoEntraEmNenhumaFaixa() {
        List<LinhaDoPeriodo> soSegunda = montagem.porPeriodo(new PeriodoDoRelatorio(SEGUNDA, SEGUNDA), Agrupamento.DIA);
        assertEquals(List.of(new LinhaDoPeriodo(SEGUNDA, SEGUNDA, Indicadores.de(2, 1, 0, 0, 1))), soSegunda);
    }

    @Test
    void buscaDaFaixaFuncionaEmPeriodoLongo() {
        var ano = new PeriodoDoRelatorio(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
        List<LinhaDoPeriodo> dias = montagem.porPeriodo(ano, Agrupamento.DIA);
        assertEquals(365, dias.size());
        assertEquals(Indicadores.de(2, 1, 0, 0, 1), dias.get(SEGUNDA.getDayOfYear() - 1).indicadores());
        assertEquals(montagem.total(), dias.stream().map(LinhaDoPeriodo::indicadores)
                .reduce(Indicadores.ZERO, Indicadores::somar));
    }

    @Test
    void porDiaDaSemanaTemSempreSeteLinhasDeSegundaADomingo() {
        List<Linha> dias = montagem.porDiaDaSemana();
        assertEquals(List.of("Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado", "Domingo"),
                dias.stream().map(Linha::nome).toList());
        assertEquals(List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L), dias.stream().map(Linha::id).toList());
        assertEquals(Indicadores.de(2, 1, 0, 0, 1), dias.get(0).indicadores());
        assertEquals(Indicadores.de(2, 1, 1, 3, 0), dias.get(1).indicadores());
        assertEquals(Indicadores.ZERO, dias.get(6).indicadores());
    }

    @Test
    void porDiaDaSemanaJuntaSemanasDiferentes() {
        var duasSegundas = new MontagemDoRelatorio(List.of(
                celula(SEGUNDA, 1, "Ana", 10, "Corte", Indicadores.de(1, 0, 0, 0, 0)),
                celula(SEGUNDA.plusWeeks(1), 1, "Ana", 10, "Corte", Indicadores.de(0, 3, 0, 0, 0)),
                celula(QUINTA, 1, "Ana", 10, "Corte", Indicadores.de(0, 1, 0, 0, 0))));
        List<Linha> dias = duasSegundas.porDiaDaSemana();
        assertEquals(Indicadores.de(1, 3, 0, 0, 0), dias.get(0).indicadores());
        assertEquals(new BigDecimal("0.7500"), dias.get(0).indicadores().taxaFaltas());
        assertEquals(Indicadores.de(0, 1, 0, 0, 0), dias.get(3).indicadores());
    }

    @Test
    void porHorarioSoTemAsHorasComAtendimentoEmOrdem() {
        var horarios = new MontagemDoRelatorio(List.of(
                celula(SEGUNDA, 14, 1, "Ana", Indicadores.de(1, 0, 0, 0, 0)),
                celula(SEGUNDA, 9, 1, "Ana", Indicadores.de(0, 1, 0, 0, 0)),
                celula(TERCA, 9, 2, "Bruno", Indicadores.de(1, 1, 0, 0, 0)),
                celula(TERCA, 18, 2, "Bruno", Indicadores.de(0, 0, 0, 1, 0)))).porHorario();
        assertEquals(List.of(
                new Linha(9, "09h", Indicadores.de(1, 2, 0, 0, 0)),
                new Linha(14, "14h", Indicadores.de(1, 0, 0, 0, 0)),
                new Linha(18, "18h", Indicadores.de(0, 0, 0, 1, 0))), horarios);
    }

    @Test
    void semCelulasOsDiasDaSemanaFicamZeradosEOsHorariosVazios() {
        var vazia = new MontagemDoRelatorio(List.of());
        assertEquals(7, vazia.porDiaDaSemana().size());
        assertTrue(vazia.porDiaDaSemana().stream().allMatch(l -> l.indicadores().equals(Indicadores.ZERO)));
        assertEquals(List.of(), vazia.porHorario());
    }

    @Test
    void porCategoriaPoeSemCategoriaPorUltimoMesmoForaDaOrdemAlfabetica() {
        var categorias = new MontagemDoRelatorio(List.of(
                new Celula(SEGUNDA, 9, 1, "Ana", 10, "Corte", 0, "Sem categoria", Indicadores.de(1, 0, 0, 0, 0)),
                new Celula(SEGUNDA, 9, 1, "Ana", 20, "Unha", 5, "Unhas", Indicadores.de(0, 1, 0, 0, 0)),
                new Celula(TERCA, 10, 2, "Bruno", 30, "Corte", 3, "Cabelo", Indicadores.de(2, 0, 0, 0, 0)),
                new Celula(TERCA, 11, 2, "Bruno", 31, "Escova", 3, "Cabelo", Indicadores.de(0, 2, 0, 0, 0))));
        assertEquals(List.of(
                new Linha(3, "Cabelo", Indicadores.de(2, 2, 0, 0, 0)),
                new Linha(5, "Unhas", Indicadores.de(0, 1, 0, 0, 0)),
                new Linha(0, "Sem categoria", Indicadores.de(1, 0, 0, 0, 0))), categorias.porCategoria());
    }

    private static Celula celula(LocalDate dia, long profissionalId, String profissional, long servicoId,
                                 String servico, Indicadores indicadores) {
        return new Celula(dia, 9, profissionalId, profissional, servicoId, servico, 0, "Sem categoria", indicadores);
    }

    private static Celula celula(LocalDate dia, int hora, long profissionalId, String profissional,
                                 Indicadores indicadores) {
        return new Celula(dia, hora, profissionalId, profissional, 10, "Corte", 0, "Sem categoria", indicadores);
    }
}
