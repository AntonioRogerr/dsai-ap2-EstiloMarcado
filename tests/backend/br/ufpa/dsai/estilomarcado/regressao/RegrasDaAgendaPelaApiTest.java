package br.ufpa.dsai.estilomarcado.regressao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import br.ufpa.dsai.estilomarcado.catalogo.model.Profissional;

/**
 * Regras de jornada, folga, jornada especial, feriado, bloqueio e afastamento
 * cadastradas pelas rotas da equipe e lidas pela consulta publica de
 * horarios, de ponta a ponta no banco real.
 */
class RegrasDaAgendaPelaApiTest extends CenarioDeAgenda {

    private Equipe centro;

    @BeforeEach
    void cenario() {
        centro = equipe("Centro");
    }

    @Test
    void jornadaSemanalPadraoGeraManhaETarde() throws Exception {
        List<String> inicios = inicios(SEGUNDA, centro.ana());
        assertEquals(11 + 15, inicios.size());
        assertEquals("2026-10-05T09:00:00", inicios.getFirst());
        assertEquals("2026-10-05T11:30:00", inicios.get(10));
        assertEquals("2026-10-05T14:00:00", inicios.get(11));
        assertEquals("2026-10-05T17:30:00", inicios.getLast());
    }

    @Test
    void domingoSemJornadaNaoTemHorario() throws Exception {
        assertEquals(List.of(), inicios(SEGUNDA.minusDays(1), null));
    }

    @Test
    void jornadaRegravadaPeloAdministradorSubstituiASemana() throws Exception {
        como(centro.admin(), put("/api/unidades/{u}/profissionais/{p}/jornada", centro.unidade().getId(),
                centro.ana().getId()), "{\"intervalos\":[{\"diaSemana\":1,\"horaInicio\":\"10:00\","
                + "\"horaFim\":\"11:00\"}]}").andExpect(status().isOk());
        assertEquals(List.of("2026-10-05T10:00:00", "2026-10-05T10:15:00", "2026-10-05T10:30:00"),
                inicios(SEGUNDA, centro.ana()));
        assertEquals(List.of(), inicios(SEGUNDA.plusDays(1), centro.ana()));
        assertEquals(26, inicios(SEGUNDA, centro.bruno()).size());
    }

    @Test
    void folgaMarcadaPeloProprioProfissionalFechaSoODeleNaquelaData() throws Exception {
        como(centro.contaAna(), post("/api/profissionais/me/excecoes"),
                "{\"data\":\"" + SEGUNDA + "\",\"tipo\":\"FOLGA\"}").andExpect(status().is2xxSuccessful());
        assertEquals(List.of(), inicios(SEGUNDA, centro.ana()));
        assertEquals(26, inicios(SEGUNDA, centro.bruno()).size());
        assertEquals(26, inicios(SEGUNDA.plusDays(1), centro.ana()).size());
    }

    @Test
    void jornadaEspecialValeSoParaAData() throws Exception {
        como(centro.admin(), post("/api/unidades/{u}/profissionais/{p}/excecoes", centro.unidade().getId(),
                centro.ana().getId()), "{\"data\":\"" + SEGUNDA + "\",\"tipo\":\"JORNADA_ESPECIAL\",\"intervalos\":"
                + "[{\"horaInicio\":\"07:00\",\"horaFim\":\"08:00\"}]}").andExpect(status().is2xxSuccessful());
        assertEquals(List.of("2026-10-05T07:00:00", "2026-10-05T07:15:00", "2026-10-05T07:30:00"),
                inicios(SEGUNDA, centro.ana()));
        assertEquals(26, inicios(SEGUNDA.plusWeeks(1), centro.ana()).size());
    }

    @Test
    void feriadoFechaAFilialERemoveloDevolveOsHorarios() throws Exception {
        long feriado = id(como(centro.admin(), post("/api/unidades/{u}/feriados", centro.unidade().getId()),
                "{\"data\":\"" + SEGUNDA + "\",\"nome\":\"Feriado municipal\"}")
                .andExpect(status().is2xxSuccessful()).andReturn());
        assertEquals(List.of(), inicios(SEGUNDA, null));

        como(centro.admin(), delete("/api/unidades/{u}/feriados/{id}", centro.unidade().getId(), feriado))
                .andExpect(status().is2xxSuccessful());
        assertEquals(52, inicios(SEGUNDA, null).size());
    }

    @Test
    void bloqueioParcialDaFilialRecortaTodosOsProfissionais() throws Exception {
        como(centro.admin(), post("/api/unidades/{u}/bloqueios", centro.unidade().getId()),
                "{\"data\":\"" + SEGUNDA + "\",\"diaInteiro\":false,\"horaInicio\":\"09:00\",\"horaFim\":\"11:00\"}")
                .andExpect(status().is2xxSuccessful());
        for (Profissional profissional : List.of(centro.ana(), centro.bruno())) {
            List<String> inicios = inicios(SEGUNDA, profissional);
            assertEquals("2026-10-05T11:00:00", inicios.getFirst());
            assertEquals(3 + 15, inicios.size());
        }
    }

    @Test
    void bloqueioDoDiaInteiroDoProprioProfissionalNaoAfetaOColega() throws Exception {
        como(centro.contaAna(), post("/api/profissionais/me/bloqueios"),
                "{\"data\":\"" + SEGUNDA + "\",\"diaInteiro\":true}").andExpect(status().is2xxSuccessful());
        assertEquals(List.of(), inicios(SEGUNDA, centro.ana()));
        assertEquals(26, inicios(SEGUNDA, centro.bruno()).size());
    }

    @Test
    void afastamentoFechaDoPrimeiroAoUltimoDia() throws Exception {
        como(centro.admin(), post("/api/unidades/{u}/profissionais/{p}/afastamentos", centro.unidade().getId(),
                centro.bruno().getId()), "{\"dataInicio\":\"" + SEGUNDA + "\",\"dataFim\":\"" + SEGUNDA.plusDays(2)
                + "\",\"tipo\":\"FERIAS\"}").andExpect(status().is2xxSuccessful());
        for (int dia = 0; dia <= 2; dia++) {
            assertEquals(List.of(), inicios(SEGUNDA.plusDays(dia), centro.bruno()));
        }
        assertEquals(26, inicios(SEGUNDA.plusDays(3), centro.bruno()).size());
        assertEquals(26, inicios(SEGUNDA, centro.ana()).size());
    }

    @ParameterizedTest(name = "hoje + {0} dias responde {1}")
    @CsvSource({"-1, 400", "0, 200", "60, 200", "61, 400"})
    void consultaPublicaRespeitaOHorizonte(int dias, int esperado) throws Exception {
        horarios(centro, centro.corte(), HOJE.plusDays(dias), null).andExpect(status().is(esperado));
    }

    @ParameterizedTest(name = "consulta com {0} responde {1}")
    @CsvSource(delimiter = ';', value = {
            "data=05/10/2026; 400",
            "data=2026-10-05&profissionalId=abc; 400",
            "profissionalId=1; 400",
            "data=2026-10-05&profissionalId=999999; 404"
    })
    void consultaPublicaComParametroInvalido(String parametros, int esperado) throws Exception {
        mvc.perform(get("/api/unidades/{u}/servicos/{s}/horarios?" + parametros, centro.unidade().getId(),
                centro.corte().getId())).andExpect(status().is(esperado));
    }

    @Test
    void profissionalDeOutraFilialNaoEntraNaConsulta() throws Exception {
        Equipe norte = equipe("Norte");
        horarios(centro, centro.corte(), SEGUNDA, norte.ana()).andExpect(status().isNotFound());
        horarios(centro, norte.corte(), SEGUNDA, null).andExpect(status().isNotFound());
    }

    @Test
    void hojeOfereceDesdeOInstanteAtualDaFilial() throws Exception {
        assertEquals("2026-10-01T09:00:00", inicios(HOJE, centro.ana()).getFirst());
    }

    private List<String> inicios(LocalDate data, Profissional profissional) throws Exception {
        return campo(horarios(centro, centro.corte(), data, profissional).andExpect(status().isOk()).andReturn(),
                "$.horarios[*].inicio");
    }
}
