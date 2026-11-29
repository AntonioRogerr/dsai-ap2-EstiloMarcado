package br.ufpa.dsai.estilomarcado.regressao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import br.ufpa.dsai.estilomarcado.catalogo.model.Profissional;

/**
 * Editar ou remover uma regra da agenda muda a consulta publica na hora: a
 * disponibilidade nunca fica presa a uma regra que deixou de existir. Tambem
 * fixa que "hoje" e o horizonte seguem o fuso da filial.
 */
class RegrasEditadasPelaApiTest extends CenarioDeAgenda {

    private static final int DIA_CHEIO = 26;
    private static final LocalDate TERCA = SEGUNDA.plusDays(1);

    private Equipe centro;
    private String base;

    @BeforeEach
    void cenario() {
        centro = equipe("Centro");
        base = "/api/unidades/" + centro.unidade().getId();
    }

    @Test
    void folgaTrocadaPorJornadaEspecialEDepoisRemovida() throws Exception {
        String rota = base + "/profissionais/" + centro.ana().getId() + "/excecoes";
        long excecao = id(como(centro.admin(), post(rota), "{\"data\":\"" + SEGUNDA + "\",\"tipo\":\"FOLGA\"}")
                .andExpect(status().isCreated()).andReturn());
        assertEquals(0, inicios(SEGUNDA, centro.ana()).size());

        como(centro.admin(), patch(rota + "/{id}", excecao), "{\"data\":\"" + SEGUNDA + "\",\"tipo\":"
                + "\"JORNADA_ESPECIAL\",\"intervalos\":[{\"horaInicio\":\"13:00\",\"horaFim\":\"14:00\"}]}")
                .andExpect(status().isOk());
        assertEquals(List.of("2026-10-05T13:00:00", "2026-10-05T13:15:00", "2026-10-05T13:30:00"),
                inicios(SEGUNDA, centro.ana()));

        como(centro.admin(), delete(rota + "/{id}", excecao)).andExpect(status().is2xxSuccessful());
        assertEquals(DIA_CHEIO, inicios(SEGUNDA, centro.ana()).size());
    }

    @Test
    void afastamentoEncurtadoDevolveOsDiasQueSairam() throws Exception {
        String rota = base + "/profissionais/" + centro.bruno().getId() + "/afastamentos";
        long afastamento = id(como(centro.admin(), post(rota), afastamento(SEGUNDA, SEGUNDA.plusDays(2)))
                .andExpect(status().isCreated()).andReturn());
        assertEquals(0, inicios(TERCA, centro.bruno()).size());

        como(centro.admin(), patch(rota + "/{id}", afastamento), afastamento(SEGUNDA, SEGUNDA))
                .andExpect(status().isOk());
        assertEquals(0, inicios(SEGUNDA, centro.bruno()).size());
        assertEquals(DIA_CHEIO, inicios(TERCA, centro.bruno()).size());

        como(centro.admin(), delete(rota + "/{id}", afastamento)).andExpect(status().is2xxSuccessful());
        assertEquals(DIA_CHEIO, inicios(SEGUNDA, centro.bruno()).size());
    }

    @Test
    void bloqueioMovidoLiberaOHorarioAntigo() throws Exception {
        long bloqueio = id(como(centro.admin(), post(base + "/bloqueios"), bloqueio("09:00", "11:00"))
                .andExpect(status().isCreated()).andReturn());
        assertEquals("2026-10-05T11:00:00", inicios(SEGUNDA, centro.ana()).getFirst());

        como(centro.admin(), patch(base + "/bloqueios/{id}", bloqueio), bloqueio("15:00", "16:00"))
                .andExpect(status().isOk());
        List<String> depois = inicios(SEGUNDA, centro.ana());
        assertEquals("2026-10-05T09:00:00", depois.getFirst());
        assertEquals(DIA_CHEIO - 5, depois.size());

        como(centro.admin(), delete(base + "/bloqueios/{id}", bloqueio)).andExpect(status().is2xxSuccessful());
        assertEquals(DIA_CHEIO, inicios(SEGUNDA, centro.ana()).size());
    }

    @Test
    void feriadoRemarcadoFechaANovaDataEAbreAAntiga() throws Exception {
        long feriado = id(como(centro.admin(), post(base + "/feriados"), feriado(SEGUNDA))
                .andExpect(status().isCreated()).andReturn());
        como(centro.admin(), patch(base + "/feriados/{id}", feriado), feriado(TERCA)).andExpect(status().isOk());
        assertEquals(2 * DIA_CHEIO, inicios(SEGUNDA, null).size());
        assertEquals(0, inicios(TERCA, null).size());
    }

    @Test
    void regraDeOutraFilialNaoEEncontrada() throws Exception {
        Equipe norte = equipe("Norte");
        long feriadoDoNorte = id(como(norte.admin(), post("/api/unidades/{u}/feriados", norte.unidade().getId()),
                feriado(SEGUNDA)).andExpect(status().isCreated()).andReturn());
        como(centro.admin(), delete(base + "/feriados/{id}", feriadoDoNorte)).andExpect(status().isNotFound());
        assertEquals(1, contar("select count(*) from feriado"));
        assertEquals(2 * DIA_CHEIO, inicios(SEGUNDA, null).size());
    }

    @ParameterizedTest(name = "filial em {0}: hoje e {1}, primeiro horario {2}")
    @CsvSource({
            "America/Sao_Paulo, 2026-10-01, 2026-10-01T09:00:00",
            "America/Noronha, 2026-10-01, 2026-10-01T10:00:00",
            "America/Manaus, 2026-10-01, 2026-10-01T09:00:00",
            "Pacific/Kiritimati, 2026-10-02, 2026-10-02T09:00:00"
    })
    void hojeEOPrimeiroHorarioSeguemOFusoDaFilial(String fuso, LocalDate hoje, String primeiro) throws Exception {
        jdbc.update("update unidade set fuso_horario=? where id=?", fuso, centro.unidade().getId());
        assertEquals(primeiro, inicios(hoje, centro.ana()).getFirst());
        horarios(centro, centro.corte(), hoje.minusDays(1), null).andExpect(status().isBadRequest());
        horarios(centro, centro.corte(), hoje.plusDays(60), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.fusoHorario").value(fuso));
        horarios(centro, centro.corte(), hoje.plusDays(61), null).andExpect(status().isBadRequest());
    }

    @Test
    void reservaGuardaOFusoDaFilialNoMomento() throws Exception {
        jdbc.update("update unidade set fuso_horario='America/Manaus' where id=?", centro.unidade().getId());
        long id = id(reservar(cliente("Joana"), centro, centro.ana(), SEGUNDA.atTime(9, 0))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.fusoHorario").value("America/Manaus"))
                .andReturn());
        jdbc.update("update unidade set fuso_horario='America/Sao_Paulo' where id=?", centro.unidade().getId());
        assertEquals("America/Manaus", jdbc.queryForObject(
                "select fuso_horario_agendamento from atendimento where id=?", String.class, id));
    }

    private List<String> inicios(LocalDate data, Profissional profissional) throws Exception {
        return campo(horarios(centro, centro.corte(), data, profissional).andExpect(status().isOk()).andReturn(),
                "$.horarios[*].inicio");
    }

    private static String afastamento(LocalDate inicio, LocalDate fim) {
        return "{\"dataInicio\":\"" + inicio + "\",\"dataFim\":\"" + fim + "\",\"tipo\":\"LICENCA\"}";
    }

    private static String bloqueio(String inicio, String fim) {
        return "{\"data\":\"" + SEGUNDA + "\",\"diaInteiro\":false,\"horaInicio\":\"" + inicio + "\",\"horaFim\":\""
                + fim + "\"}";
    }

    private static String feriado(LocalDate data) {
        return "{\"data\":\"" + data + "\",\"nome\":\"Feriado local\"}";
    }
}
