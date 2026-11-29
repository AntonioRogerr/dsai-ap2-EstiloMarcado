package br.ufpa.dsai.estilomarcado.regressao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Matriz de permissao da disponibilidade: a equipe da filial le a agenda dos
 * profissionais, so o administrador da filial e o proprio profissional a
 * alteram, feriados e bloqueios da filial sao do administrador e o
 * profissional mexe apenas nos proprios bloqueios.
 */
class PermissoesDeDisponibilidadeTest extends MatrizDeAcesso {

    private static final LocalDate TERCA = SEGUNDA.plusDays(1);
    private static final String PERIODO = "de=2026-10-01&ate=2026-10-31";
    private static final String JORNADA = "{\"intervalos\":[{\"diaSemana\":1,\"horaInicio\":\"09:00\","
            + "\"horaFim\":\"12:00\"},{\"diaSemana\":2,\"horaInicio\":\"08:00\",\"horaFim\":\"12:00\"}]}";

    @ParameterizedTest(name = "{0} le {1} da Ana: {2}")
    @CsvSource({
            "ANONIMO, jornada, 401", "DONO, jornada, 403", "PROFISSIONAL, jornada, 200",
            "PROFISSIONAL_NORTE, jornada, 403", "RECEPCAO, jornada, 200", "ADMIN, jornada, 200",
            "ADMIN_NORTE, jornada, 403",
            "DONO, janelas?data=2026-10-06, 403", "PROFISSIONAL, janelas?data=2026-10-06, 200",
            "RECEPCAO, janelas?data=2026-10-06, 200", "RECEPCAO_NORTE, janelas?data=2026-10-06, 403",
            "DONO, excecoes?" + PERIODO + ", 403", "RECEPCAO, excecoes?" + PERIODO + ", 200",
            "PROFISSIONAL, excecoes?" + PERIODO + ", 200", "ADMIN_NORTE, excecoes?" + PERIODO + ", 403",
            "OUTRO_CLIENTE, afastamentos?" + PERIODO + ", 403", "ADMIN, afastamentos?" + PERIODO + ", 200",
            "PROFISSIONAL, afastamentos?" + PERIODO + ", 200", "PROFISSIONAL_NORTE, afastamentos?" + PERIODO + ", 403"
    })
    void leituraDaAgendaDoProfissional(String ator, String recurso, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, get("/api/unidades/{u}/profissionais/{p}/" + recurso,
                centro.unidade().getId(), centro.ana().getId())));
    }

    @ParameterizedTest(name = "{0} regrava a jornada da Ana: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 403", "PROFISSIONAL, 200", "PROFISSIONAL_NORTE, 403", "RECEPCAO, 403",
            "ADMIN, 200", "ADMIN_NORTE, 403"})
    void escritaDaJornada(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, put("/api/unidades/{u}/profissionais/{p}/jornada",
                centro.unidade().getId(), centro.ana().getId()), JORNADA));
        assertEquals(esperado == 200 ? 2 : 12, contar("select count(*) from jornada_intervalo where profissional_id=?",
                centro.ana().getId()));
    }

    @ParameterizedTest(name = "{0} cria folga da Ana: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 403", "PROFISSIONAL, 201", "RECEPCAO, 403", "ADMIN, 201",
            "ADMIN_NORTE, 403"})
    void escritaDeExcecao(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, post("/api/unidades/{u}/profissionais/{p}/excecoes",
                centro.unidade().getId(), centro.ana().getId()), "{\"data\":\"" + TERCA + "\",\"tipo\":\"FOLGA\"}"));
        assertEquals(esperado == 201 ? 1 : 0, contar("select count(*) from excecao_jornada"));
    }

    @ParameterizedTest(name = "{0} cria afastamento da Ana: {1}")
    @CsvSource({"ANONIMO, 401", "OUTRO_CLIENTE, 403", "PROFISSIONAL, 201", "RECEPCAO, 403", "ADMIN, 201",
            "RECEPCAO_NORTE, 403"})
    void escritaDeAfastamento(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, post("/api/unidades/{u}/profissionais/{p}/afastamentos",
                centro.unidade().getId(), centro.ana().getId()), "{\"dataInicio\":\"" + TERCA + "\",\"dataFim\":\""
                + TERCA.plusDays(1) + "\",\"tipo\":\"FERIAS\"}"));
        assertEquals(esperado == 201 ? 1 : 0, contar("select count(*) from afastamento"));
    }

    @ParameterizedTest(name = "{0} lista {1} da filial: {2}")
    @CsvSource({
            "ANONIMO, feriados, 401", "DONO, feriados, 403", "PROFISSIONAL, feriados, 200",
            "RECEPCAO, feriados, 200", "ADMIN, feriados, 200", "ADMIN_NORTE, feriados, 403",
            "DONO, bloqueios, 403", "PROFISSIONAL, bloqueios, 200", "RECEPCAO, bloqueios, 200",
            "PROFISSIONAL_NORTE, bloqueios, 403"
    })
    void leituraDaFilial(String ator, String recurso, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, get("/api/unidades/{u}/" + recurso + "?" + PERIODO,
                centro.unidade().getId())));
    }

    @ParameterizedTest(name = "{0} cria feriado: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 403", "PROFISSIONAL, 403", "RECEPCAO, 403", "ADMIN, 201",
            "ADMIN_NORTE, 403"})
    void escritaDeFeriado(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, post("/api/unidades/{u}/feriados", centro.unidade().getId()),
                "{\"data\":\"" + TERCA + "\",\"nome\":\"Aniversario da cidade\"}"));
        assertEquals(esperado == 201 ? 1 : 0, contar("select count(*) from feriado"));
    }

    @ParameterizedTest(name = "{0} cria bloqueio da filial: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 403", "PROFISSIONAL, 403", "RECEPCAO, 403", "ADMIN, 201",
            "ADMIN_NORTE, 403"})
    void escritaDeBloqueioDaFilial(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, post("/api/unidades/{u}/bloqueios", centro.unidade().getId()),
                "{\"data\":\"" + TERCA + "\",\"diaInteiro\":true}"));
        assertEquals(esperado == 201 ? 1 : 0, contar("select count(*) from bloqueio_agenda"));
    }

    @ParameterizedTest(name = "{0} abre /api/profissionais/me/{1}: {2}")
    @CsvSource({
            "ANONIMO, jornada, 401", "PROFISSIONAL, jornada, 200", "PROFISSIONAL_NORTE, jornada, 200",
            "DONO, jornada, 403", "RECEPCAO, jornada, 403", "ADMIN, jornada, 403",
            "PROFISSIONAL, janelas?data=2026-10-06, 200", "ADMIN, janelas?data=2026-10-06, 403",
            "PROFISSIONAL, excecoes?" + PERIODO + ", 200", "RECEPCAO, excecoes?" + PERIODO + ", 403",
            "PROFISSIONAL, afastamentos?" + PERIODO + ", 200", "DONO, afastamentos?" + PERIODO + ", 403"
    })
    void autoatendimentoDoProfissional(String ator, String recurso, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, get("/api/profissionais/me/" + recurso)));
    }

    @Test
    void autoatendimentoAlteraSoAAgendaDaSessao() throws Exception {
        como("PROFISSIONAL", put("/api/profissionais/me/jornada"), JORNADA).andExpect(status().isOk());
        assertEquals(2, contar("select count(*) from jornada_intervalo where profissional_id=?", centro.ana().getId()));
        assertEquals(12, contar("select count(*) from jornada_intervalo where profissional_id=?", centro.bruno().getId()));
        como("PROFISSIONAL", put("/api/unidades/{u}/profissionais/{p}/jornada", centro.unidade().getId(),
                centro.bruno().getId()), JORNADA).andExpect(status().isForbidden());
    }

    @Test
    void profissionalSoMexeNosPropriosBloqueios() throws Exception {
        long daFilial = id(como("ADMIN", post("/api/unidades/{u}/bloqueios", centro.unidade().getId()),
                "{\"data\":\"" + TERCA + "\",\"diaInteiro\":false,\"horaInicio\":\"09:00\",\"horaFim\":\"10:00\"}")
                .andExpect(status().isCreated()).andReturn());
        long doBruno = id(como("ADMIN", post("/api/unidades/{u}/bloqueios", centro.unidade().getId()),
                "{\"profissionalId\":" + centro.bruno().getId() + ",\"data\":\"" + TERCA + "\",\"diaInteiro\":true}")
                .andExpect(status().isCreated()).andReturn());
        long proprio = id(como("PROFISSIONAL", post("/api/profissionais/me/bloqueios"),
                "{\"data\":\"" + TERCA + "\",\"diaInteiro\":false,\"horaInicio\":\"15:00\",\"horaFim\":\"16:00\"}")
                .andExpect(status().isCreated()).andReturn());

        String outroHorario = "{\"data\":\"" + TERCA + "\",\"diaInteiro\":false,\"horaInicio\":\"16:00\","
                + "\"horaFim\":\"17:00\"}";
        como("PROFISSIONAL", patch("/api/profissionais/me/bloqueios/{id}", daFilial), outroHorario)
                .andExpect(status().isForbidden());
        como("PROFISSIONAL", delete("/api/profissionais/me/bloqueios/{id}", doBruno)).andExpect(status().isForbidden());
        como("PROFISSIONAL", post("/api/profissionais/me/bloqueios"), "{\"profissionalId\":" + centro.bruno().getId()
                + ",\"data\":\"" + TERCA + "\",\"diaInteiro\":true}").andExpect(status().isForbidden());
        como("PROFISSIONAL", patch("/api/profissionais/me/bloqueios/{id}", proprio), outroHorario)
                .andExpect(status().isOk());
        como("PROFISSIONAL", delete("/api/profissionais/me/bloqueios/{id}", proprio))
                .andExpect(status().is2xxSuccessful());
        assertEquals(2, contar("select count(*) from bloqueio_agenda"));
    }

    @Test
    void profissionalInativoNaoAlteraAPropriaAgenda() throws Exception {
        jdbc.update("update profissional set ativo=false where id=?", centro.ana().getId());
        como("PROFISSIONAL", put("/api/profissionais/me/jornada"), JORNADA).andExpect(status().isForbidden());
        como("PROFISSIONAL", post("/api/profissionais/me/bloqueios"), "{\"data\":\"" + TERCA
                + "\",\"diaInteiro\":true}").andExpect(status().isForbidden());
        assertEquals(12, contar("select count(*) from jornada_intervalo where profissional_id=?", centro.ana().getId()));
    }

    @Test
    void profissionalDeOutraFilialNaoEEncontradoPelaRotaDaFilial() throws Exception {
        como("ADMIN", get("/api/unidades/{u}/profissionais/{p}/jornada", centro.unidade().getId(),
                norte.ana().getId())).andExpect(status().isNotFound());
        como("ADMIN", put("/api/unidades/{u}/profissionais/{p}/jornada", centro.unidade().getId(),
                norte.ana().getId()), JORNADA).andExpect(status().isNotFound());
    }
}
