package br.ufpa.dsai.estilomarcado.disponibilidade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import br.ufpa.dsai.estilomarcado.catalogo.model.Profissional;
import br.ufpa.dsai.estilomarcado.disponibilidade.service.CalculadoraJanelas;
import br.ufpa.dsai.estilomarcado.disponibilidade.service.JanelaTrabalho;

/**
 * A consulta publica usa {@code calcularEmLote} e a reserva usa
 * {@code calcular}. Os dois caminhos precisam oferecer as mesmas janelas,
 * senao o cliente veria um horario que a reserva recusa (ou o contrario).
 */
class JanelasEmLoteTest {

    private static final LocalDate TERCA = ComposicaoDeJanelasTest.TERCA;

    /** Tres profissionais com jornadas diferentes na terca; cada cenario acrescenta regras. */
    record Equipe(RegrasEmMemoria regras, Profissional ana, Profissional bruno, Profissional carla) {
        static Equipe nova() {
            RegrasEmMemoria regras = new RegrasEmMemoria();
            Equipe equipe = new Equipe(regras, regras.profissional("Ana"), regras.profissional("Bruno"),
                    regras.profissional("Carla"));
            regras.jornada(equipe.ana, 2, "09:00", "12:00").jornada(equipe.ana, 2, "14:00", "18:00")
                    .jornada(equipe.bruno, 2, "08:00", "17:00").jornada(equipe.carla, 3, "09:00", "12:00");
            return equipe;
        }

        List<Profissional> todos() {
            return List.of(ana, bruno, carla);
        }
    }

    static Stream<Arguments> cenarios() {
        return Stream.of(
                cenario("so jornada semanal", e -> { }),
                cenario("folga de um", e -> e.regras().folga(e.ana(), TERCA)),
                cenario("jornada especial de um", e -> e.regras()
                        .jornadaEspecial(e.bruno(), TERCA, "13:00", "15:00", "07:00", "08:30")),
                cenario("jornada especial em dia sem jornada", e -> e.regras()
                        .jornadaEspecial(e.carla(), TERCA, "10:00", "11:00")),
                cenario("afastamento de um", e -> e.regras()
                        .afastamento(e.bruno(), TERCA.minusDays(3), TERCA)),
                cenario("bloqueio parcial da filial", e -> e.regras().bloqueio(null, TERCA, "10:00", "11:30")),
                cenario("bloqueio parcial de um", e -> e.regras().bloqueio(e.ana(), TERCA, "15:00", "16:00")),
                cenario("bloqueio do dia inteiro de um", e -> e.regras().bloqueioDiaInteiro(e.bruno(), TERCA)),
                cenario("bloqueios somados", e -> e.regras().bloqueio(null, TERCA, "09:30", "10:00")
                        .bloqueio(e.bruno(), TERCA, "12:00", "13:00").bloqueio(e.ana(), TERCA, "11:00", "14:30")),
                cenario("bloqueio sobre jornada especial", e -> e.regras()
                        .jornadaEspecial(e.ana(), TERCA, "08:00", "12:00").bloqueio(null, TERCA, "09:00", "09:45")),
                cenario("profissional inativo", e -> e.ana().setAtivo(false)),
                cenario("regras de outro dia", e -> e.regras().folga(e.ana(), TERCA.plusDays(1))
                        .bloqueioDiaInteiro(null, TERCA.minusDays(1)).afastamento(e.bruno(), TERCA.plusDays(1),
                                TERCA.plusDays(9))),
                cenario("feriado", e -> e.regras().feriado(TERCA)),
                cenario("bloqueio do dia inteiro da filial", e -> e.regras().bloqueioDiaInteiro(null, TERCA)),
                cenario("filial inativa", e -> e.regras().unidade.setAtiva(false)),
                cenario("folga de um e bloqueio de outro", e -> e.regras().folga(e.bruno(), TERCA)
                        .bloqueio(e.ana(), TERCA, "09:00", "18:00")),
                cenario("jornadas especiais para todos", e -> e.regras()
                        .jornadaEspecial(e.ana(), TERCA, "06:00", "07:00")
                        .jornadaEspecial(e.bruno(), TERCA, "20:00", "22:00")
                        .jornadaEspecial(e.carla(), TERCA, "12:00", "12:30")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cenarios")
    void loteOfereceAsMesmasJanelasQueOCalculoIndividual(Consumer<Equipe> preparar) {
        Equipe equipe = Equipe.nova();
        preparar.accept(equipe);
        CalculadoraJanelas calculadora = equipe.regras().calculadora();

        Map<Long, List<JanelaTrabalho>> lote = calculadora.calcularEmLote(equipe.todos(), TERCA);

        for (Profissional profissional : equipe.todos()) {
            assertEquals(calculadora.calcular(profissional, TERCA),
                    lote.getOrDefault(profissional.getId(), List.of()), profissional.getNome());
        }
    }

    @Test
    void loteSemProfissionaisEVazio() {
        assertTrue(Equipe.nova().regras().calculadora().calcularEmLote(List.of(), TERCA).isEmpty());
    }

    @Test
    void loteDevolveUmaEntradaPorProfissionalAtivo() {
        Equipe equipe = Equipe.nova();
        equipe.carla().setAtivo(false);
        Map<Long, List<JanelaTrabalho>> lote = equipe.regras().calculadora().calcularEmLote(equipe.todos(), TERCA);
        assertEquals(List.of(ComposicaoDeJanelasTest.j("09:00", "12:00"), ComposicaoDeJanelasTest.j("14:00", "18:00")),
                lote.get(equipe.ana().getId()));
        assertEquals(List.of(ComposicaoDeJanelasTest.j("08:00", "17:00")), lote.get(equipe.bruno().getId()));
        assertEquals(List.of(), lote.get(equipe.carla().getId()));
    }

    @Test
    void loteComTodosInativosEVazio() {
        Equipe equipe = Equipe.nova();
        equipe.todos().forEach(profissional -> profissional.setAtivo(false));
        assertTrue(equipe.regras().calculadora().calcularEmLote(equipe.todos(), TERCA).isEmpty());
    }

    private static Arguments cenario(String nome, Consumer<Equipe> preparar) {
        return Arguments.of(Named.of(nome, preparar));
    }
}
