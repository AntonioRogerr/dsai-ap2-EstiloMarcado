package br.ufpa.dsai.estilomarcado.disponibilidade;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import br.ufpa.dsai.estilomarcado.catalogo.model.Profissional;
import br.ufpa.dsai.estilomarcado.disponibilidade.service.JanelaTrabalho;

/**
 * Caracteriza a ordem de composicao da {@code CalculadoraJanelas}: filial e
 * profissional ativos, feriado, afastamento, excecao da data, jornada semanal
 * e bloqueios.
 */
class ComposicaoDeJanelasTest {

    static final LocalDate TERCA = LocalDate.of(2026, 10, 6);
    static final LocalDate QUARTA = TERCA.plusDays(1);

    RegrasEmMemoria regras;
    Profissional ana;
    Profissional bruno;

    @BeforeEach
    void cenario() {
        regras = new RegrasEmMemoria();
        ana = regras.profissional("Ana");
        bruno = regras.profissional("Bruno");
        regras.jornada(ana, 2, "14:00", "18:00").jornada(ana, 2, "09:00", "12:00").jornada(ana, 1, "08:00", "10:00");
    }

    @Test
    void jornadaSemanalDoDiaVemOrdenada() {
        assertEquals(List.of(j("09:00", "12:00"), j("14:00", "18:00")), janelas(ana, TERCA));
    }

    @Test
    void diaSemJornadaFicaFechado() {
        assertEquals(List.of(), janelas(ana, QUARTA));
        assertEquals(List.of(), janelas(bruno, TERCA));
    }

    @Test
    void filialInativaFechaODia() {
        regras.unidade.setAtiva(false);
        assertEquals(List.of(), janelas(ana, TERCA));
    }

    @Test
    void profissionalInativoFicaSemJanelas() {
        ana.setAtivo(false);
        assertEquals(List.of(), janelas(ana, TERCA));
    }

    @Test
    void feriadoDaFilialFechaSoAquelaData() {
        regras.feriado(TERCA);
        assertEquals(List.of(), janelas(ana, TERCA));
        assertEquals(List.of(j("08:00", "10:00")), janelas(ana, TERCA.plusDays(6)));
    }

    @ParameterizedTest(name = "afastamento de {0} a {1} fecha {2}? {3}")
    @CsvSource({
            "2026-10-06, 2026-10-06, 2026-10-06, true",
            "2026-10-01, 2026-10-06, 2026-10-06, true",
            "2026-10-06, 2026-10-20, 2026-10-06, true",
            "2026-10-01, 2026-10-30, 2026-10-06, true",
            "2026-10-01, 2026-10-05, 2026-10-06, false",
            "2026-10-07, 2026-10-30, 2026-10-06, false"
    })
    void afastamentoValeDoPrimeiroAoUltimoDia(LocalDate inicio, LocalDate fim, LocalDate data, boolean fecha) {
        regras.afastamento(ana, inicio, fim);
        assertEquals(fecha ? List.of() : List.of(j("09:00", "12:00"), j("14:00", "18:00")), janelas(ana, data));
    }

    @Test
    void afastamentoDeUmProfissionalNaoAfetaOutro() {
        regras.jornada(bruno, 2, "10:00", "11:00").afastamento(ana, TERCA, TERCA);
        assertEquals(List.of(j("10:00", "11:00")), janelas(bruno, TERCA));
    }

    @Test
    void folgaFechaODiaMesmoComJornadaSemanal() {
        regras.folga(ana, TERCA);
        assertEquals(List.of(), janelas(ana, TERCA));
        assertEquals(List.of(j("08:00", "10:00")), janelas(ana, TERCA.plusDays(6)));
    }

    @Test
    void jornadaEspecialSubstituiAJornadaSemanal() {
        regras.jornadaEspecial(ana, TERCA, "15:00", "16:00", "10:00", "11:00");
        assertEquals(List.of(j("10:00", "11:00"), j("15:00", "16:00")), janelas(ana, TERCA));
    }

    @Test
    void jornadaEspecialAbreDiaSemJornadaSemanal() {
        regras.jornadaEspecial(ana, QUARTA, "08:00", "09:30");
        assertEquals(List.of(j("08:00", "09:30")), janelas(ana, QUARTA));
    }

    @Test
    void feriadoEAfastamentoPrevalecemSobreJornadaEspecial() {
        regras.jornadaEspecial(ana, TERCA, "10:00", "11:00").jornadaEspecial(ana, QUARTA, "10:00", "11:00")
                .feriado(TERCA).afastamento(ana, QUARTA, QUARTA);
        assertEquals(List.of(), janelas(ana, TERCA));
        assertEquals(List.of(), janelas(ana, QUARTA));
    }

    @Test
    void bloqueioDoDiaInteiroDoProfissionalOuDaFilialFechaODia() {
        regras.bloqueioDiaInteiro(ana, TERCA);
        assertEquals(List.of(), janelas(ana, TERCA));

        RegrasEmMemoria daFilial = new RegrasEmMemoria();
        Profissional carla = daFilial.profissional("Carla");
        daFilial.jornada(carla, 2, "09:00", "12:00").bloqueioDiaInteiro(null, TERCA);
        assertEquals(List.of(), daFilial.calculadora().calcular(carla, TERCA));
    }

    @Test
    void bloqueioDeOutroProfissionalNaoAfeta() {
        regras.bloqueioDiaInteiro(bruno, TERCA).bloqueio(bruno, TERCA, "09:00", "18:00");
        assertEquals(List.of(j("09:00", "12:00"), j("14:00", "18:00")), janelas(ana, TERCA));
    }

    @ParameterizedTest(name = "bloqueio {0}-{1} deixa {2}")
    @CsvSource(delimiter = ';', value = {
            "10:00; 11:00; 09:00-10:00 11:00-12:00 14:00-18:00",
            "08:00; 09:30; 09:30-12:00 14:00-18:00",
            "11:30; 13:00; 09:00-11:30 14:00-18:00",
            "09:00; 12:00; 14:00-18:00",
            "08:00; 13:00; 14:00-18:00",
            "12:00; 14:00; 09:00-12:00 14:00-18:00",
            "11:00; 15:00; 09:00-11:00 15:00-18:00",
            "09:00; 18:00; ",
            "17:45; 18:00; 09:00-12:00 14:00-17:45"
    })
    void bloqueioParcialRecortaAsJanelas(LocalTime inicio, LocalTime fim, String esperado) {
        regras.bloqueio(ana, TERCA, inicio.toString(), fim.toString());
        assertEquals(lista(esperado), janelas(ana, TERCA));
    }

    @Test
    void bloqueiosDaFilialEDoProfissionalSeSomam() {
        regras.bloqueio(null, TERCA, "10:00", "10:30").bloqueio(ana, TERCA, "11:00", "11:30")
                .bloqueio(ana, TERCA, "16:00", "17:00");
        assertEquals(List.of(j("09:00", "10:00"), j("10:30", "11:00"), j("11:30", "12:00"),
                j("14:00", "16:00"), j("17:00", "18:00")), janelas(ana, TERCA));
    }

    @Test
    void bloqueiosSobrepostosNaoDeixamSobra() {
        regras.bloqueio(ana, TERCA, "09:30", "10:30").bloqueio(null, TERCA, "10:00", "11:00");
        assertEquals(List.of(j("09:00", "09:30"), j("11:00", "12:00"), j("14:00", "18:00")), janelas(ana, TERCA));
    }

    @Test
    void bloqueioRecortaJornadaEspecial() {
        regras.jornadaEspecial(ana, TERCA, "08:00", "12:00").bloqueio(null, TERCA, "09:00", "10:00");
        assertEquals(List.of(j("08:00", "09:00"), j("10:00", "12:00")), janelas(ana, TERCA));
    }

    @Test
    void bloqueioQueAtravessaDoisIntervalosDaJornadaEspecial() {
        regras.jornadaEspecial(ana, TERCA, "08:00", "10:00", "11:00", "13:00").bloqueio(ana, TERCA, "09:30", "11:30");
        assertEquals(lista("08:00-09:30 11:30-13:00"), janelas(ana, TERCA));
    }

    @Test
    void bloqueioDoDiaInteiroDaFilialPrevaleceSobreJornadaEspecial() {
        regras.jornadaEspecial(ana, QUARTA, "08:00", "12:00").bloqueioDiaInteiro(null, QUARTA);
        assertEquals(List.of(), janelas(ana, QUARTA));
    }

    @Test
    void afastamentoDeVariosDiasFechaCadaUmDeles() {
        regras.jornada(ana, 3, "09:00", "12:00").afastamento(ana, TERCA, QUARTA);
        assertEquals(List.of(), janelas(ana, TERCA));
        assertEquals(List.of(), janelas(ana, QUARTA));
        assertEquals(List.of(j("09:00", "12:00"), j("14:00", "18:00")), janelas(ana, TERCA.plusWeeks(1)));
    }

    @Test
    void bloqueioDeOutraDataNaoAfeta() {
        regras.bloqueioDiaInteiro(ana, QUARTA).bloqueio(null, QUARTA, "09:00", "12:00");
        assertEquals(List.of(j("09:00", "12:00"), j("14:00", "18:00")), janelas(ana, TERCA));
    }

    List<JanelaTrabalho> janelas(Profissional profissional, LocalDate data) {
        return regras.calculadora().calcular(profissional, data);
    }

    static JanelaTrabalho j(String inicio, String fim) {
        return new JanelaTrabalho(LocalTime.parse(inicio), LocalTime.parse(fim));
    }

    /** Converte "09:00-10:00 11:00-12:00" em janelas; texto vazio vira lista vazia. */
    static List<JanelaTrabalho> lista(String texto) {
        if (texto == null || texto.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(texto.trim().split("\\s+"))
                .map(par -> j(par.substring(0, 5), par.substring(6))).toList();
    }
}
