package br.ufpa.dsai.estilomarcado.catalogo.condicao;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.catalogo.model.Profissional;

/** API das condicoes por profissional, com PostgreSQL e a cadeia de seguranca real. */
class CondicoesPelaApiTest extends CenarioDeCondicoes {

    @Test
    void administradorDefineCondicoesQueAAgendaPassaAUsar() throws Exception {
        definir(centro.admin(), centro.bruno(), "{\"preco\":80.00,\"duracaoMinutos\":60}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preco").value(80.0))
                .andExpect(jsonPath("$.duracaoMinutos").value(60))
                .andExpect(jsonPath("$.intervaloMinutos").value(0))
                .andExpect(jsonPath("$.precoProprio").value(80.0))
                .andExpect(jsonPath("$.intervaloProprio").value(nullValue()))
                .andExpect(jsonPath("$.proprias").value(true));

        horarios(centro, centro.corte(), SEGUNDA, centro.bruno())
                .andExpect(jsonPath("$.horarios[0].fim").value("2026-10-05T10:00:00"));
    }

    @Test
    void consultaPublicaDoServicoMostraPrecoEDuracaoDeCadaProfissional() throws Exception {
        definir(centro.admin(), centro.bruno(), "{\"preco\":80.00,\"duracaoMinutos\":60}").andExpect(status().isOk());
        String ana = "$.profissionais[?(@.id == " + centro.ana().getId() + ")]";
        String bruno = "$.profissionais[?(@.id == " + centro.bruno().getId() + ")]";

        mvc.perform(get("/api/servicos/{id}", centro.corte().getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preco").value(50.0))
                .andExpect(jsonPath(ana + ".preco", contains(50.0)))
                .andExpect(jsonPath(ana + ".duracaoMinutos", contains(30)))
                .andExpect(jsonPath(bruno + ".preco", contains(80.0)))
                .andExpect(jsonPath(bruno + ".duracaoMinutos", contains(60)));
        mvc.perform(get("/api/unidades/{id}/servicos", centro.unidade().getId()))
                .andExpect(jsonPath("$[0].profissionais[?(@.id == " + centro.bruno().getId() + ")].preco",
                        contains(80.0)));
    }

    @Test
    void listaTodosOsHabilitadosComOQueVemDoServicoEOQueEProprio() throws Exception {
        definir(centro.admin(), centro.bruno(), "{\"intervaloMinutos\":10}").andExpect(status().isOk());

        como(centro.admin(), get("/api/servicos/{id}/condicoes", centro.corte().getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].profissionalNome", contains("Ana Centro", "Bruno Centro")))
                .andExpect(jsonPath("$[0].proprias").value(false))
                .andExpect(jsonPath("$[0].preco").value(50.0))
                .andExpect(jsonPath("$[0].duracaoMinutos").value(30))
                .andExpect(jsonPath("$[1].proprias").value(true))
                .andExpect(jsonPath("$[1].intervaloMinutos").value(10))
                .andExpect(jsonPath("$[1].precoProprio").value(nullValue()));
    }

    @Test
    void removerOuDefinirSemNenhumCampoVoltaAoPadraoDoServico() throws Exception {
        definir(centro.admin(), centro.bruno(), "{\"duracaoMinutos\":60}").andExpect(status().isOk());
        como(centro.admin(), delete("/api/servicos/{s}/profissionais/{p}/condicoes", centro.corte().getId(),
                centro.bruno().getId())).andExpect(status().isNoContent());
        assertEquals(0, contar("select count(*) from condicao_profissional_servico"));

        definir(centro.admin(), centro.bruno(), "{\"duracaoMinutos\":60}").andExpect(status().isOk());
        definir(centro.admin(), centro.bruno(), "{}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.proprias").value(false))
                .andExpect(jsonPath("$.duracaoMinutos").value(30));
        assertEquals(0, contar("select count(*) from condicao_profissional_servico"));
    }

    @Test
    void redefinirTrocaOsCamposEApagaOsQueNaoVieram() throws Exception {
        definir(centro.admin(), centro.bruno(), "{\"preco\":80.00,\"duracaoMinutos\":60}").andExpect(status().isOk());

        definir(centro.admin(), centro.bruno(), "{\"preco\":90.00}")
                .andExpect(jsonPath("$.preco").value(90.0))
                .andExpect(jsonPath("$.duracaoMinutos").value(30))
                .andExpect(jsonPath("$.duracaoPropria").value(nullValue()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"preco\":-1}", "{\"preco\":10.999}", "{\"duracaoMinutos\":0}",
            "{\"intervaloMinutos\":-5}", "{\"duracaoMinutos\":\"meia hora\"}"})
    void corpoInvalidoResponde400ENaoGrava(String corpo) throws Exception {
        definir(centro.admin(), centro.bruno(), corpo).andExpect(status().isBadRequest());
        assertEquals(0, contar("select count(*) from condicao_profissional_servico"));
    }

    @Test
    void profissionalNaoHabilitadoResponde422EServicoInexistente404() throws Exception {
        Profissional carla = profissionais.save(new Profissional("Carla", centro.unidade()));
        definir(centro.admin(), carla, "{\"preco\":10}").andExpect(status().isUnprocessableEntity());
        Equipe norte = equipe("Norte");
        definir(centro.admin(), norte.ana(), "{\"preco\":10}").andExpect(status().isUnprocessableEntity());
        como(centro.admin(), put("/api/servicos/{s}/profissionais/{p}/condicoes", 999_999, centro.ana().getId()),
                "{\"preco\":10}").andExpect(status().isNotFound());
    }

    @Test
    void desabilitarOProfissionalNoServicoApagaAsCondicoesDele() throws Exception {
        definir(centro.admin(), centro.bruno(), "{\"duracaoMinutos\":60}").andExpect(status().isOk());

        como(centro.admin(), put("/api/servicos/{id}", centro.corte().getId()),
                "{\"nome\":\"Corte\",\"duracaoMinutos\":30,\"preco\":50.00,\"profissionalIds\":["
                        + centro.ana().getId() + "]}").andExpect(status().isOk());

        assertEquals(0, contar("select count(*) from condicao_profissional_servico"));
    }

    @Test
    void soOAdministradorDaFilialDoServicoLeOuAlteraAsCondicoes() throws Exception {
        mvc.perform(get("/api/servicos/{id}/condicoes", centro.corte().getId())).andExpect(status().isUnauthorized());
        Equipe norte = equipe("Norte");
        for (Usuario semPermissao : List.of(cliente("Joana"), centro.recepcao(), centro.contaAna(), norte.admin())) {
            como(semPermissao, get("/api/servicos/{id}/condicoes", centro.corte().getId()))
                    .andExpect(status().isForbidden());
            definir(semPermissao, centro.bruno(), "{\"preco\":1}").andExpect(status().isForbidden());
            como(semPermissao, delete("/api/servicos/{s}/profissionais/{p}/condicoes", centro.corte().getId(),
                    centro.bruno().getId())).andExpect(status().isForbidden());
        }
        assertEquals(0, contar("select count(*) from condicao_profissional_servico"));
    }

    @Test
    void filialInativaNaoAceitaCondicoes() throws Exception {
        jdbc.update("update unidade set ativa = false where id = ?", centro.unidade().getId());

        definir(centro.admin(), centro.bruno(), "{\"preco\":80}").andExpect(status().isForbidden());
    }

    private ResultActions definir(Usuario quem, Profissional profissional, String corpo) throws Exception {
        return como(quem, put("/api/servicos/{s}/profissionais/{p}/condicoes", centro.corte().getId(),
                profissional.getId()), corpo);
    }
}
