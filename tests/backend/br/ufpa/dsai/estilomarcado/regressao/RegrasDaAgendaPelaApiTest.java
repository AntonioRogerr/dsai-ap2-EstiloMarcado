package br.ufpa.dsai.estilomarcado.regressao;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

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
 * horarios, de ponta a ponta no banco real. Editar ou remover uma regra muda
 * a consulta na hora: a disponibilidade nunca fica presa a uma regra que
 * deixou de existir. "Hoje" e o horizonte seguem o fuso da filial.
 */
class RegrasDaAgendaPelaApiTest extends CenarioDeAgenda {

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
        return inicios(centro, centro.corte(), data, profissional);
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
