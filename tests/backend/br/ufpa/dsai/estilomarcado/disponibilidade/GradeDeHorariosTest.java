package br.ufpa.dsai.estilomarcado.disponibilidade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import br.ufpa.dsai.estilomarcado.disponibilidade.service.CalculadoraHorarios;
import br.ufpa.dsai.estilomarcado.disponibilidade.service.CalculadoraHorarios.Ocupacao;
import br.ufpa.dsai.estilomarcado.disponibilidade.service.JanelaTrabalho;

/**
 * Caracteriza a grade de 15 minutos, o encaixe do servico na janela e a
 * leitura das ocupacoes pela {@link CalculadoraHorarios}. Complementa
 * {@code CalculadoraHorariosTest} com as bordas que a agenda precisa manter.
 */
class GradeDeHorariosTest {

    private static final ZoneId BELEM = ZoneId.of("America/Belem");
    private static final LocalDate DATA = LocalDate.of(2026, 10, 6);
    private static final Instant ANTES = Instant.parse("2026-10-01T00:00:00Z");

    private final CalculadoraHorarios calculadora = new CalculadoraHorarios();

    @ParameterizedTest(name = "janela iniciando {0} oferece primeiro {1}")
    @CsvSource({
            "09:00, 09:00",
            "09:00:01, 09:15",
            "09:01, 09:15",
            "09:14, 09:15",
            "09:15, 09:15",
            "09:16, 09:30",
            "09:44, 09:45",
            "09:59, 10:00"
    })
    void primeiroInicioEOProximoMultiploDeQuinze(LocalTime inicioJanela, LocalTime esperado) {
        List<LocalDateTime> horarios = manha(janela(inicioJanela, LocalTime.of(11, 0)), List.of(), 15, 0);
        assertEquals(DATA.atTime(esperado), horarios.getFirst());
    }

    @ParameterizedTest(name = "servico de {0} min em janela de 3 h gera {1} inicios")
    @CsvSource({
            "15, 12",
            "20, 11",
            "30, 11",
            "45, 10",
            "50, 9",
            "60, 9",
            "90, 7",
            "170, 1",
            "180, 1",
            "181, 0",
            "25, 11",
            "35, 10",
            "100, 6",
            "120, 5",
            "165, 2"
    })
    void quantidadeDeIniciosDependeDaDuracao(int duracao, int esperado) {
        List<LocalDateTime> horarios = manha(janela(LocalTime.of(9, 0), LocalTime.NOON), List.of(), duracao, 0);
        assertEquals(esperado, horarios.size());
        horarios.forEach(inicio -> {
            assertEquals(0, inicio.getMinute() % 15, "inicio fora da grade: " + inicio);
            assertTrue(!inicio.plusMinutes(duracao).toLocalTime().isAfter(LocalTime.NOON));
        });
    }

    @Test
    void janelasDoMesmoDiaSaoPercorridasNaOrdemRecebida() {
        List<LocalDateTime> horarios = manha(List.of(
                new JanelaTrabalho(LocalTime.of(9, 0), LocalTime.of(10, 0)),
                new JanelaTrabalho(LocalTime.of(14, 0), LocalTime.of(15, 0))), List.of(), 30, 0);
        assertEquals(List.of(DATA.atTime(9, 0), DATA.atTime(9, 15), DATA.atTime(9, 30),
                DATA.atTime(14, 0), DATA.atTime(14, 15), DATA.atTime(14, 30)), horarios);
    }

    @Test
    void intervaloDoCandidatoPrecisaCaberAntesDaProximaOcupacao() {
        List<LocalDateTime> horarios = manha(janela(LocalTime.of(9, 0), LocalTime.NOON),
                List.of(new Ocupacao(DATA.atTime(9, 0), 30, 0), new Ocupacao(DATA.atTime(10, 30), 30, 0)), 30, 30);
        assertEquals(List.of(DATA.atTime(9, 30), DATA.atTime(11, 0), DATA.atTime(11, 15), DATA.atTime(11, 30)),
                horarios);
    }

    @Test
    void ordemDasOcupacoesNaoMudaOResultado() {
        List<Ocupacao> emOrdem = List.of(new Ocupacao(DATA.atTime(9, 15), 45, 15),
                new Ocupacao(DATA.atTime(10, 45), 20, 0), new Ocupacao(DATA.atTime(11, 30), 15, 0));
        List<Ocupacao> invertidas = new java.util.ArrayList<>(emOrdem);
        java.util.Collections.reverse(invertidas);
        List<JanelaTrabalho> janela = janela(LocalTime.of(8, 0), LocalTime.NOON);
        assertEquals(manha(janela, emOrdem, 30, 0), manha(janela, invertidas, 30, 0));
        assertEquals(List.of(DATA.atTime(8, 0), DATA.atTime(8, 15), DATA.atTime(8, 30), DATA.atTime(8, 45),
                DATA.atTime(10, 15)), manha(janela, emOrdem, 30, 0));
    }

    @Test
    void semJanelaNaoHaHorario() {
        assertEquals(List.of(), manha(List.of(), List.of(), 30, 0));
    }

    @Test
    void servicoQueTerminaNaMeiaNoiteNaoEOferecido() {
        List<LocalDateTime> horarios = manha(janela(LocalTime.of(23, 0), LocalTime.of(23, 59)), List.of(), 15, 0);
        assertEquals(List.of(DATA.atTime(23, 0), DATA.atTime(23, 15), DATA.atTime(23, 30)), horarios);
    }

    @Test
    void ocupacaoComDuracaoForaDaGradeEmpurraParaOProximoQuarto() {
        List<LocalDateTime> horarios = manha(janela(LocalTime.of(9, 0), LocalTime.of(10, 30)),
                List.of(new Ocupacao(DATA.atTime(9, 0), 20, 0)), 30, 0);
        assertEquals(List.of(DATA.atTime(9, 30), DATA.atTime(9, 45), DATA.atTime(10, 0)), horarios);
    }

    @Test
    void ocupacoesEmSequenciaDeixamLivreSoODepois() {
        List<LocalDateTime> horarios = manha(janela(LocalTime.of(9, 0), LocalTime.of(11, 0)),
                List.of(new Ocupacao(DATA.atTime(9, 0), 30, 0), new Ocupacao(DATA.atTime(9, 30), 30, 0)), 30, 0);
        assertEquals(List.of(DATA.atTime(10, 0), DATA.atTime(10, 15), DATA.atTime(10, 30)), horarios);
    }

    @Test
    void candidatoQueTerminaComIntervaloNoInicioDaOcupacaoEhAceito() {
        List<LocalDateTime> horarios = manha(janela(LocalTime.of(9, 0), LocalTime.of(10, 0)),
                List.of(new Ocupacao(DATA.atTime(10, 0), 30, 0)), 30, 15);
        assertEquals(List.of(DATA.atTime(9, 0), DATA.atTime(9, 15)), horarios);
    }

    @Test
    void ocupacaoQueTerminaComIntervaloNoInicioDoCandidatoLiberaOCandidato() {
        List<LocalDateTime> horarios = manha(janela(LocalTime.of(9, 0), LocalTime.of(10, 30)),
                List.of(new Ocupacao(DATA.atTime(9, 0), 30, 15)), 30, 0);
        assertEquals(List.of(DATA.atTime(9, 45), DATA.atTime(10, 0)), horarios);
    }

    @Test
    void ocupacaoDoDiaAnteriorQueAtravessaAMeiaNoiteOcupaAMadrugada() {
        List<LocalDateTime> horarios = manha(janela(LocalTime.MIDNIGHT, LocalTime.of(1, 30)),
                List.of(new Ocupacao(DATA.minusDays(1).atTime(23, 30), 30, 30)), 30, 0);
        assertEquals(List.of(DATA.atTime(0, 30), DATA.atTime(0, 45), DATA.atTime(1, 0)), horarios);
    }

    @Test
    void ocupacaoDeOutroDiaOuForaDaJanelaNaoAfeta() {
        List<Ocupacao> ocupacoes = List.of(new Ocupacao(DATA.plusDays(1).atTime(9, 0), 60, 0),
                new Ocupacao(DATA.atTime(15, 0), 60, 0));
        assertEquals(manha(janela(LocalTime.of(9, 0), LocalTime.of(10, 0)), List.of(), 30, 0),
                manha(janela(LocalTime.of(9, 0), LocalTime.of(10, 0)), ocupacoes, 30, 0));
    }

    @Test
    void inicioExatamenteNoInstanteAtualAindaEOferecido() {
        Instant dezHoras = DATA.atTime(10, 0).atZone(BELEM).toInstant();
        assertEquals(List.of(DATA.atTime(10, 0), DATA.atTime(10, 15)),
                calculadora.calcular(DATA, BELEM, dezHoras, janela(LocalTime.of(9, 0), LocalTime.of(11, 0)),
                        List.of(), 45, 0));
        assertEquals(List.of(DATA.atTime(10, 15)),
                calculadora.calcular(DATA, BELEM, dezHoras.plusMillis(1),
                        janela(LocalTime.of(9, 0), LocalTime.of(11, 0)), List.of(), 45, 0));
    }

    @Test
    void relogioEInterpretadoNoFusoDaFilial() {
        Instant agora = Instant.parse("2026-10-06T13:00:00Z");
        List<JanelaTrabalho> janela = janela(LocalTime.of(9, 0), LocalTime.of(11, 0));
        assertEquals(DATA.atTime(10, 0),
                calculadora.calcular(DATA, BELEM, agora, janela, List.of(), 30, 0).getFirst());
        assertEquals(DATA.atTime(9, 0),
                calculadora.calcular(DATA, ZoneId.of("America/Manaus"), agora, janela, List.of(), 30, 0)
                        .getFirst());
    }

    private List<LocalDateTime> manha(List<JanelaTrabalho> janelas, List<Ocupacao> ocupacoes,
                                      int duracao, int intervalo) {
        return calculadora.calcular(DATA, BELEM, ANTES, janelas, ocupacoes, duracao, intervalo);
    }

    private static List<JanelaTrabalho> janela(LocalTime inicio, LocalTime fim) {
        return List.of(new JanelaTrabalho(inicio, fim));
    }
}
