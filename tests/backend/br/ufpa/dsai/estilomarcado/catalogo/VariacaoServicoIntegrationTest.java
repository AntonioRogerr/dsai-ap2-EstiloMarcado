package br.ufpa.dsai.estilomarcado.catalogo;

import static br.ufpa.dsai.estilomarcado.catalogo.AcessoDeTeste.administradorDa;
import static br.ufpa.dsai.estilomarcado.catalogo.AcessoDeTeste.cliente;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;

/**
 * API de variacoes contra um PostgreSQL real: cadastro pelo administrador da
 * filial, lista publica so com variacoes ativas de servico agendavel.
 */
@Testcontainers
class VariacaoServicoIntegrationTest extends ApiDoCatalogoTeste {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Test
    void administradorCadastraEditaEDesativaVariacoes() throws Exception {
        long corte = servicoAgendavel(centro, "Corte", null);
        long degrade = idDe(criar(corte, "{\"nome\":\" Degrade \",\"preco\":55.00,\"duracaoMinutos\":45,"
                + "\"intervaloMinutos\":10,\"descricao\":\"Laterais na maquina\",\"ordem\":1}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nome").value("Degrade"))
                .andExpect(jsonPath("$.servicoId").value(corte))
                .andExpect(jsonPath("$.intervaloMinutos").value(10))
                .andReturn().getResponse().getContentAsString());

        enviar(put("/api/variacoes/{id}", degrade), administradorDa(centro.getId()),
                "{\"nome\":\"Degrade navalhado\",\"preco\":65.50,\"duracaoMinutos\":50}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Degrade navalhado"))
                .andExpect(jsonPath("$.preco").value(65.5))
                .andExpect(jsonPath("$.ordem").value(0));

        mvc.perform(patch("/api/variacoes/{id}/desativar", degrade).with(administradorDa(centro.getId())).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ativa").value(false));
        mvc.perform(get("/api/servicos/{id}/variacoes", corte).param("somenteAtivas", "false")
                        .with(administradorDa(centro.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].ativa").value(false));
        mvc.perform(get("/api/servicos/{id}/variacoes", corte).with(cliente()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void listaPublicaMostraSoAsAtivasPorOrdemEDepoisPorNome() throws Exception {
        long corte = servicoAgendavel(centro, "Corte", null);
        criar(corte, variacao("Tesoura", 3)).andExpect(status().isCreated());
        criar(corte, variacao("Social", 1)).andExpect(status().isCreated());
        criar(corte, variacao("Infantil", 1)).andExpect(status().isCreated());
        long antiga = idDe(criar(corte, variacao("Antiga", 0)).andReturn().getResponse().getContentAsString());
        mvc.perform(patch("/api/variacoes/{id}/desativar", antiga).with(administradorDa(centro.getId())).with(csrf()))
                .andExpect(status().isOk());

        mvc.perform(get("/api/servicos/{id}/variacoes", corte).with(cliente()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nome").value(contains("Infantil", "Social", "Tesoura")));
    }

    @Test
    void servicoQueNaoEAgendavelNaoMostraVariacoesAoPublico() throws Exception {
        long semProfissional = idDe(enviar(post("/api/unidades/{id}/servicos", centro.getId()),
                administradorDa(centro.getId()), servico("Coloracao", null, null))
                .andReturn().getResponse().getContentAsString());
        criar(semProfissional, variacao("Mechas", 0)).andExpect(status().isCreated());

        mvc.perform(get("/api/servicos/{id}/variacoes", semProfissional).with(cliente()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/servicos/{id}/variacoes", semProfissional).param("somenteAtivas", "false")
                        .with(administradorDa(centro.getId())))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].nome").value("Mechas"));
    }

    @Test
    void nomeRepetidoNoServicoResponde409PelaValidacaoEPeloIndice() throws Exception {
        long corte = servicoAgendavel(centro, "Corte", null);
        long barba = servicoAgendavel(centro, "Barba", null);
        criar(corte, variacao("Social", 0)).andExpect(status().isCreated());

        criar(corte, variacao("SOCIAL", 0)).andExpect(status().isConflict());
        criar(barba, variacao("Social", 0)).andExpect(status().isCreated());

        jdbc.update("INSERT INTO variacao_servico(servico_id, nome, preco, duracao_minutos) VALUES (?, ' Navalha ', 10, 10)",
                corte);
        criar(corte, variacao("Navalha", 0))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("VARIACAO_DUPLICADA"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"nome\":\"x\",\"preco\":10,\"duracaoMinutos\":30}",
            "{\"nome\":\"Social\",\"preco\":-1,\"duracaoMinutos\":30}",
            "{\"nome\":\"Social\",\"preco\":10.999,\"duracaoMinutos\":30}",
            "{\"nome\":\"Social\",\"duracaoMinutos\":30}",
            "{\"nome\":\"Social\",\"preco\":10,\"duracaoMinutos\":0}",
            "{\"nome\":\"Social\",\"preco\":10,\"duracaoMinutos\":30,\"intervaloMinutos\":-5}",
            "{\"nome\":\"Social\",\"preco\":10,\"duracaoMinutos\":30,\"ordem\":1000}"})
    void corpoInvalidoResponde400ENaoGrava(String corpo) throws Exception {
        long corte = servicoAgendavel(centro, "Corte", null);

        criar(corte, corpo).andExpect(status().isBadRequest());
        mvc.perform(get("/api/servicos/{id}/variacoes", corte).with(cliente()))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void soOAdministradorDaFilialDoServicoAlteraOuVeAsInativas() throws Exception {
        long corte = servicoAgendavel(centro, "Corte", null);
        long social = idDe(criar(corte, variacao("Social", 0)).andReturn().getResponse().getContentAsString());

        mvc.perform(post("/api/servicos/{id}/variacoes", corte).with(csrf())
                        .contentType("application/json").content(variacao("Navalha", 0)))
                .andExpect(status().isUnauthorized());
        for (RequestPostProcessor semPermissao : List.of(cliente(), administradorDa(norte.getId()))) {
            enviar(post("/api/servicos/{id}/variacoes", corte), semPermissao, variacao("Navalha", 0))
                    .andExpect(status().isForbidden());
            enviar(put("/api/variacoes/{id}", social), semPermissao, variacao("Social VIP", 0))
                    .andExpect(status().isForbidden());
            mvc.perform(patch("/api/variacoes/{id}/desativar", social).with(semPermissao).with(csrf()))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/servicos/{id}/variacoes", corte).param("somenteAtivas", "false").with(semPermissao))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/servicos/{id}/variacoes", corte).with(cliente()))
                .andExpect(jsonPath("$[*].nome").value(contains("Social")))
                .andExpect(jsonPath("$[0].ativa").value(true));
    }

    @Test
    void visitanteSemLoginVeSoAListaPublica() throws Exception {
        long corte = servicoAgendavel(centro, "Corte", null);
        criar(corte, variacao("Social", 0)).andExpect(status().isCreated());

        mvc.perform(get("/api/servicos/{id}/variacoes", corte))
                .andExpect(status().isOk()).andExpect(jsonPath("$[*].nome").value(contains("Social")));
        mvc.perform(get("/api/servicos/{id}/variacoes", corte).param("somenteAtivas", "false"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void servicoOuVariacaoInexistenteResponde404() throws Exception {
        enviar(post("/api/servicos/{id}/variacoes", 999_999), administradorDa(centro.getId()), variacao("Social", 0))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/api/variacoes/{id}/ativar", 999_999).with(administradorDa(centro.getId())).with(csrf()))
                .andExpect(status().isNotFound());
    }

    private ResultActions criar(long servicoId, String corpo) throws Exception {
        return enviar(post("/api/servicos/{id}/variacoes", servicoId), administradorDa(centro.getId()), corpo);
    }

    private static String variacao(String nome, int ordem) {
        return "{\"nome\":\"" + nome + "\",\"preco\":40.00,\"duracaoMinutos\":30,\"ordem\":" + ordem + "}";
    }
}
