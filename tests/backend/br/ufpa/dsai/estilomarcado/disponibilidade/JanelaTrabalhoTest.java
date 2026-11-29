package br.ufpa.dsai.estilomarcado.disponibilidade;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalTime;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import br.ufpa.dsai.estilomarcado.disponibilidade.service.JanelaTrabalho;

/**
 * Caracteriza a janela semiaberta {@code [inicio, fim)} usada pelo motor de
 * disponibilidade e pela recusa de alteracoes que invalidam atendimentos.
 */
class JanelaTrabalhoTest {

    private final JanelaTrabalho manha = new JanelaTrabalho(LocalTime.of(9, 0), LocalTime.NOON);

    @ParameterizedTest(name = "[{0}, {1}) cabe na manha? {2}")
    @CsvSource({
            "09:00, 12:00, true",
            "09:00, 09:15, true",
            "11:45, 12:00, true",
            "10:00, 11:00, true",
            "08:45, 09:15, false",
            "11:45, 12:15, false",
            "08:00, 13:00, false",
            "08:00, 09:00, false",
            "12:00, 12:30, false"
    })
    void contemSoIntervalosInteiramenteDentro(LocalTime inicio, LocalTime fim, boolean esperado) {
        assertEquals(esperado, manha.contem(inicio, fim));
    }

    @ParameterizedTest(name = "[{0}, {1}) toca a manha? {2}")
    @CsvSource({
            "08:00, 09:00, false",
            "12:00, 13:00, false",
            "08:00, 09:01, true",
            "11:59, 13:00, true",
            "10:00, 10:15, true",
            "08:00, 13:00, true",
            "09:00, 12:00, true",
            "07:00, 08:00, false"
    })
    void intersectaIgnoraBordasEncostadas(LocalTime inicio, LocalTime fim, boolean esperado) {
        assertEquals(esperado, manha.intersecta(inicio, fim));
    }

    @ParameterizedTest(name = "janela [{0}, {1}) e simetrica com [09:00, 12:00)")
    @CsvSource({
            "08:00, 09:00",
            "08:00, 09:30",
            "10:00, 11:00",
            "11:30, 12:30",
            "12:00, 12:30"
    })
    void interseccaoESimetrica(LocalTime inicio, LocalTime fim) {
        JanelaTrabalho outra = new JanelaTrabalho(inicio, fim);
        assertEquals(manha.intersecta(inicio, fim), outra.intersecta(manha.inicio(), manha.fim()));
    }
}
