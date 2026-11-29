package br.ufpa.dsai.estilomarcado.regressao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Filiais em fusos com horario de verao: a agenda nao oferece nem aceita
 * inicios em horas que nao existem (o relogio pula) ou que acontecem duas
 * vezes (o relogio volta), e o servico precisa durar no relogio real o que
 * promete. As duas transicoes caem dentro do horizonte de 60 dias.
 */
class TransicoesDeFusoTest extends CenarioDeAgenda {

    /** Em 04/10/2026 Sydney adianta de 02:00 para 03:00. */
    private static final LocalDate AVANCO_SYDNEY = LocalDate.of(2026, 10, 4);
    /** Em 01/11/2026 Nova York volta de 02:00 para 01:00. */
    private static final LocalDate RECUO_NOVA_YORK = LocalDate.of(2026, 11, 1);

    private Equipe centro;
    private Usuario joana;

    @BeforeEach
    void madrugadaDeDomingo() {
        centro = equipe("Centro");
        joana = cliente("Joana");
        jornada(centro.ana(), 7, "00:00", "04:00");
    }

    @ParameterizedTest(name = "Sydney, {0}: oferecido? {1}")
    @CsvSource({
            "00:00, true", "01:00, true", "01:15, true", "01:30, false", "01:45, false",
            "02:00, false", "02:30, false", "03:00, true", "03:30, true"
    })
    void avancoDoRelogioNaoOfereceHoraInexistente(String hora, boolean oferecido) throws Exception {
        usarFuso("Australia/Sydney");
        assertOferecidoEAceito(AVANCO_SYDNEY, hora, oferecido);
    }

    @ParameterizedTest(name = "Nova York, {0}: oferecido? {1}")
    @CsvSource({
            "00:00, true", "00:15, true", "00:30, false", "01:00, false", "01:30, false",
            "01:45, false", "02:00, true", "03:30, true"
    })
    void recuoDoRelogioNaoOfereceHoraRepetida(String hora, boolean oferecido) throws Exception {
        usarFuso("America/New_York");
        assertOferecidoEAceito(RECUO_NOVA_YORK, hora, oferecido);
    }

    @ParameterizedTest(name = "{0} no domingo comum oferece {1} inicios")
    @CsvSource({"Australia/Sydney, 15", "America/New_York, 15"})
    void domingoSemTransicaoOfereceAMadrugadaInteira(String fuso, int esperado) throws Exception {
        usarFuso(fuso);
        LocalDate domingoComum = AVANCO_SYDNEY.plusWeeks(1);
        List<String> inicios = campo(horarios(centro, centro.corte(), domingoComum, centro.ana())
                .andExpect(status().isOk()).andReturn(), "$.horarios[*].inicio");
        assertEquals(esperado, inicios.size());
    }

    private void usarFuso(String fuso) {
        jdbc.update("update unidade set fuso_horario=? where id=?", fuso, centro.unidade().getId());
    }

    private void assertOferecidoEAceito(LocalDate data, String hora, boolean oferecido) throws Exception {
        LocalDateTime inicio = data.atTime(java.time.LocalTime.parse(hora));
        List<String> inicios = campo(horarios(centro, centro.corte(), data, centro.ana())
                .andExpect(status().isOk()).andReturn(), "$.horarios[*].inicio");
        assertEquals(oferecido, inicios.contains(inicio + ":00"), inicios.toString());
        reservar(joana, centro, centro.ana(), inicio).andExpect(status().is(oferecido ? 201 : 409));
    }
}
