package br.ufpa.dsai.estilomarcado.regressao;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Matriz de permissao do catalogo, da equipe da filial e do painel do
 * profissional: consultas publicas abertas, escrita so pelo administrador da
 * propria filial e painel exclusivo do perfil profissional.
 */
class PermissoesDaEquipeTest extends MatrizDeAcesso {

    @ParameterizedTest(name = "{0} consulta {1}: 200")
    @CsvSource({"ANONIMO, servicos", "ANONIMO, catalogo", "ANONIMO, profissionais", "ANONIMO, publico",
            "DONO, servicos", "ADMIN_NORTE, profissionais"})
    void consultasPublicasDaFilial(String ator, String recurso) throws Exception {
        assertEquals(200, responde(ator, get("/api/unidades/{u}/" + recurso, centro.unidade().getId())));
    }

    @ParameterizedTest(name = "{0} cadastra servico no Centro: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 403", "PROFISSIONAL, 403", "RECEPCAO, 403", "ADMIN, 201",
            "ADMIN_NORTE, 403"})
    void cadastroDeServico(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, post("/api/unidades/{u}/servicos", centro.unidade().getId()),
                "{\"nome\":\"Hidratacao\",\"duracaoMinutos\":45,\"preco\":80.00,\"profissionalIds\":["
                        + centro.ana().getId() + "]}"));
        assertEquals(esperado == 201 ? 2 : 1, contar("select count(*) from servico where unidade_id=?",
                centro.unidade().getId()));
    }

    @ParameterizedTest(name = "{0} altera o corte: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 403", "PROFISSIONAL, 403", "RECEPCAO, 403", "ADMIN, 200",
            "ADMIN_NORTE, 403"})
    void edicaoDeServico(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, put("/api/servicos/{id}", centro.corte().getId()),
                "{\"nome\":\"Corte classico\",\"duracaoMinutos\":30,\"preco\":55.00,\"profissionalIds\":["
                        + centro.ana().getId() + "," + centro.bruno().getId() + "]}"));
        assertEquals(esperado == 200 ? "Corte classico" : "Corte", jdbc.queryForObject(
                "select nome from servico where id=?", String.class, centro.corte().getId()));
    }

    @ParameterizedTest(name = "{0} desativa o corte: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 403", "RECEPCAO, 403", "ADMIN, 200", "ADMIN_NORTE, 403"})
    void desativacaoDeServico(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, patch("/api/servicos/{id}/desativar", centro.corte().getId())));
        assertEquals(esperado != 200, jdbc.queryForObject("select ativo from servico where id=?", Boolean.class,
                centro.corte().getId()));
    }

    @ParameterizedTest(name = "{0} cria categoria: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 403", "PROFISSIONAL, 403", "RECEPCAO, 403", "ADMIN, 201",
            "ADMIN_NORTE, 403"})
    void cadastroDeCategoria(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, post("/api/unidades/{u}/categorias", centro.unidade().getId()),
                "{\"nome\":\"Cabelo\"}"));
    }

    @ParameterizedTest(name = "{0} cadastra profissional: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 403", "PROFISSIONAL, 403", "RECEPCAO, 403", "ADMIN, 201",
            "ADMIN_NORTE, 403"})
    void cadastroDeProfissional(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, post("/api/unidades/{u}/profissionais", centro.unidade().getId()),
                "{\"nome\":\"Carla\"}"));
        assertEquals(esperado == 201 ? 3 : 2, contar("select count(*) from profissional where unidade_id=?",
                centro.unidade().getId()));
    }

    @ParameterizedTest(name = "{0} desativa a Ana: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 403", "PROFISSIONAL, 403", "RECEPCAO, 403", "ADMIN_NORTE, 403"})
    void edicaoDeProfissionalForaDoAdministrador(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, patch("/api/unidades/{u}/profissionais/{id}", centro.unidade().getId(),
                centro.ana().getId()), "{\"nome\":\"Ana Centro\",\"ativo\":false}"));
        assertEquals(true, jdbc.queryForObject("select ativo from profissional where id=?", Boolean.class,
                centro.ana().getId()));
    }

    @ParameterizedTest(name = "{0} consulta os dados internos da filial: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 403", "PROFISSIONAL, 403", "RECEPCAO, 403", "ADMIN, 200",
            "ADMIN_NORTE, 403"})
    void dadosInternosDaFilial(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, get("/api/unidades/{u}", centro.unidade().getId())));
    }

    @ParameterizedTest(name = "{0} renomeia a filial: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 403", "PROFISSIONAL, 403", "RECEPCAO, 403", "ADMIN, 200",
            "ADMIN_NORTE, 403"})
    void edicaoDaFilial(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, patch("/api/unidades/{u}", centro.unidade().getId()),
                "{\"nome\":\"Centro Novo\",\"fusoHorario\":\"America/Sao_Paulo\"}"));
        assertEquals(esperado == 200 ? "Centro Novo" : "Centro", jdbc.queryForObject(
                "select nome from unidade where id=?", String.class, centro.unidade().getId()));
    }

    @ParameterizedTest(name = "{0} lista a equipe interna: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 403", "PROFISSIONAL, 403", "RECEPCAO, 403", "ADMIN, 200",
            "ADMIN_NORTE, 403"})
    void usuariosInternos(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, get("/api/unidades/{u}/usuarios-internos", centro.unidade().getId())));
    }

    @ParameterizedTest(name = "{0} abre o painel do profissional: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 403", "PROFISSIONAL, 200", "PROFISSIONAL_NORTE, 200", "RECEPCAO, 403",
            "ADMIN, 403"})
    void painelDoProfissional(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, get("/api/painel/agenda").param("data", SEGUNDA.toString())));
    }

    @Test
    void painelMostraSoAAgendaDoProfissionalDaSessao() throws Exception {
        reservar(dono, centro, centro.bruno(), SEGUNDA.atTime(11, 0)).andExpect(status().isCreated());
        List<String> daAna = campo(como("PROFISSIONAL", get("/api/painel/agenda").param("data", SEGUNDA.toString()))
                .andReturn(), "$..inicio");
        assertEquals(List.of("2026-10-05T10:00:00"), daAna);
        como("PROFISSIONAL_NORTE", get("/api/painel/agenda").param("data", SEGUNDA.toString()))
                .andExpect(jsonPath("$..inicio").isEmpty());
    }

    @Test
    void servicoDesativadoSaiDaConsultaPublicaMasAReservaFica() throws Exception {
        como("ADMIN", patch("/api/servicos/{id}/desativar", centro.corte().getId())).andExpect(status().isOk());
        horarios(centro, centro.corte(), SEGUNDA, null).andExpect(status().isNotFound());
        como("DONO", get("/api/agendamentos/{id}", reservaDoDono))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.servicoAtivo").value(false))
                .andExpect(jsonPath("$.status").value("AGENDADO"));
    }
}
