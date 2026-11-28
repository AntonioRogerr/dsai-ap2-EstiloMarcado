package br.ufpa.dsai.estilomarcado.catalogo;

import static br.ufpa.dsai.estilomarcado.catalogo.AcessoDeTeste.administradorDa;
import static br.ufpa.dsai.estilomarcado.catalogo.AcessoDeTeste.cliente;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;

import br.ufpa.dsai.estilomarcado.catalogo.model.CategoriaServico;
import br.ufpa.dsai.estilomarcado.catalogo.model.Profissional;
import br.ufpa.dsai.estilomarcado.catalogo.model.Unidade;
import br.ufpa.dsai.estilomarcado.catalogo.repository.CategoriaServicoRepository;
import br.ufpa.dsai.estilomarcado.catalogo.repository.ProfissionalRepository;
import br.ufpa.dsai.estilomarcado.catalogo.repository.UnidadeRepository;

/**
 * API e repositorio de categorias, e o servico agrupado nelas, contra um
 * PostgreSQL real.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class CategoriaServicoIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired UnidadeRepository unidades;
    @Autowired CategoriaServicoRepository categorias;
    @Autowired ProfissionalRepository profissionais;

    Unidade centro;
    Unidade norte;

    @BeforeEach
    void filiais() {
        jdbc.execute("UPDATE servico SET categoria_id = NULL");
        jdbc.execute("DELETE FROM categoria_servico");
        centro = unidades.save(new Unidade("Unidade Centro"));
        norte = unidades.save(new Unidade("Unidade Norte"));
    }

    @Test
    void administradorCriaEditaDesativaEReativaCategoria() throws Exception {
        long id = criar(centro, "{\"nome\":\"  Cabelo  \",\"descricao\":\"Cortes e escova\",\"ordem\":2}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nome").value("Cabelo"))
                .andExpect(jsonPath("$.unidadeId").value(centro.getId()))
                .andExpect(jsonPath("$.ativa").value(true))
                .andReturn().getResponse().getContentAsString().transform(this::idDe);

        enviar(put("/api/categorias/{id}", id), administradorDa(centro.getId()),
                "{\"nome\":\"Cabelo e penteado\",\"ordem\":1}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Cabelo e penteado"))
                .andExpect(jsonPath("$.descricao").value(nullValue()))
                .andExpect(jsonPath("$.ordem").value(1));

        mvc.perform(patch("/api/categorias/{id}/desativar", id).with(administradorDa(centro.getId())).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ativa").value(false));
        mvc.perform(patch("/api/categorias/{id}/ativar", id).with(administradorDa(centro.getId())).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ativa").value(true));
    }

    @Test
    void listaAtivasEInativasPorOrdemEDepoisPorNome() throws Exception {
        salvar(centro, "Unhas", 5, true);
        salvar(centro, "Barba", 1, false);
        salvar(centro, "Cabelo", 1, true);
        salvar(norte, "Estetica", 0, true);

        mvc.perform(get("/api/unidades/{id}/categorias", centro.getId()).with(administradorDa(centro.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].nome").value("Barba"))
                .andExpect(jsonPath("$[0].ativa").value(false))
                .andExpect(jsonPath("$[1].nome").value("Cabelo"))
                .andExpect(jsonPath("$[2].nome").value("Unhas"));
    }

    @Test
    void nomeRepetidoNaFilialResponde409MasOutraFilialPodeUsar() throws Exception {
        salvar(centro, "Cabelo", 0, false);

        criar(centro, "{\"nome\":\"CABELO\"}").andExpect(status().isConflict());
        criar(norte, "{\"nome\":\"Cabelo\"}").andExpect(status().isCreated());
    }

    @Test
    void cadastroSimultaneoBarradoPeloIndiceTambemResponde409() throws Exception {
        // Nome gravado com espacos, como faria um cadastro que passou pela
        // validacao ao mesmo tempo: so o indice unico percebe a repeticao.
        jdbc.update("INSERT INTO categoria_servico(unidade_id, nome) VALUES (?, ' Cabelo ')", centro.getId());

        criar(centro, "{\"nome\":\"Cabelo\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CATEGORIA_DUPLICADA"));
    }

    @Test
    void corpoInvalidoResponde400() throws Exception {
        criar(centro, "{\"nome\":\" \"}").andExpect(status().isBadRequest());
        criar(centro, "{\"nome\":\"Cabelo\",\"ordem\":1000}").andExpect(status().isBadRequest());
        criar(centro, "{\"nome\":\"Cabelo\",\"ordem\":-1}").andExpect(status().isBadRequest());
        criar(centro, "{\"nome\":\"Cabelo\",\"descricao\":\"" + "x".repeat(501) + "\"}")
                .andExpect(status().isBadRequest());
        assertTrue(categorias.findByUnidadeIdOrderByOrdemAscNomeAscIdAsc(centro.getId()).isEmpty());
    }

    @Test
    void soOAdministradorDaPropriaFilialAcessaAsCategorias() throws Exception {
        long id = salvar(centro, "Cabelo", 0, true).getId();
        String corpo = "{\"nome\":\"Barba\"}";

        mvc.perform(get("/api/unidades/{id}/categorias", centro.getId())).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/unidades/{id}/categorias", centro.getId()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isUnauthorized());

        for (RequestPostProcessor semPermissao : List.of(cliente(), administradorDa(norte.getId()))) {
            mvc.perform(get("/api/unidades/{id}/categorias", centro.getId()).with(semPermissao))
                    .andExpect(status().isForbidden());
            enviar(post("/api/unidades/{id}/categorias", centro.getId()), semPermissao, corpo)
                    .andExpect(status().isForbidden());
            enviar(put("/api/categorias/{id}", id), semPermissao, corpo).andExpect(status().isForbidden());
            mvc.perform(patch("/api/categorias/{id}/desativar", id).with(semPermissao).with(csrf()))
                    .andExpect(status().isForbidden());
        }
        assertEquals("Cabelo", categorias.findById(id).orElseThrow().getNome());
        assertTrue(categorias.findById(id).orElseThrow().isAtiva());
    }

    @Test
    void categoriaInexistenteResponde404() throws Exception {
        mvc.perform(patch("/api/categorias/{id}/ativar", 999_999).with(administradorDa(centro.getId())).with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    void filialInativaNaoAceitaCategoriaNova() throws Exception {
        centro.setAtiva(false);
        unidades.save(centro);

        criar(centro, "{\"nome\":\"Cabelo\"}").andExpect(status().isForbidden());
    }

    @Test
    void repositorioComparaNomesSemDiferenciarMaiusculasEIgnoraAPropriaCategoria() {
        CategoriaServico cabelo = salvar(centro, "Cabelo", 0, true);

        assertTrue(categorias.existsByUnidadeIdAndNomeIgnoreCase(centro.getId(), "cAbElO"));
        assertFalse(categorias.existsByUnidadeIdAndNomeIgnoreCase(norte.getId(), "Cabelo"));
        assertFalse(categorias.existsByUnidadeIdAndNomeIgnoreCaseAndIdNot(centro.getId(), "cabelo", cabelo.getId()));
    }

    @Test
    void servicoCriadoNaCategoriaDevolveIdENomeDelaEContinuaAgendavel() throws Exception {
        long cabelo = salvar(centro, "Cabelo", 0, true).getId();
        long ana = profissionais.save(new Profissional("Ana", centro)).getId();

        enviar(post("/api/unidades/{id}/servicos", centro.getId()), administradorDa(centro.getId()),
                servico("Corte", cabelo, ana))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.categoriaId").value(cabelo))
                .andExpect(jsonPath("$.categoriaNome").value("Cabelo"));

        mvc.perform(get("/api/unidades/{id}/servicos", centro.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nome").value("Corte"))
                .andExpect(jsonPath("$[0].categoriaNome").value("Cabelo"));
    }

    @Test
    void edicaoSemCategoriaTiraOServicoDelaEDesativarACategoriaNaoDesativaOServico() throws Exception {
        long cabelo = salvar(centro, "Cabelo", 0, true).getId();
        long ana = profissionais.save(new Profissional("Ana", centro)).getId();
        long corte = idDe(enviar(post("/api/unidades/{id}/servicos", centro.getId()),
                administradorDa(centro.getId()), servico("Corte", cabelo, ana))
                .andReturn().getResponse().getContentAsString());

        mvc.perform(patch("/api/categorias/{id}/desativar", cabelo).with(administradorDa(centro.getId())).with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/servicos/{id}", corte))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ativo").value(true));

        enviar(put("/api/servicos/{id}", corte), administradorDa(centro.getId()), servico("Corte", null, ana))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoriaId").value(nullValue()))
                .andExpect(jsonPath("$.categoriaNome").value(nullValue()));
    }

    @Test
    void servicoNaoUsaCategoriaDeOutraFilialNemInexistente() throws Exception {
        long daNorte = salvar(norte, "Barba", 0, true).getId();

        enviar(post("/api/unidades/{id}/servicos", centro.getId()), administradorDa(centro.getId()),
                servico("Barba completa", daNorte, null))
                .andExpect(status().isUnprocessableEntity());
        enviar(post("/api/unidades/{id}/servicos", centro.getId()), administradorDa(centro.getId()),
                servico("Barba completa", 999_999L, null))
                .andExpect(status().isNotFound());
        assertEquals(0, jdbc.queryForObject(
                "SELECT count(*) FROM servico WHERE unidade_id = ?", Integer.class, centro.getId()));
    }

    private String servico(String nome, Long categoriaId, Long profissionalId) {
        return "{\"nome\":\"" + nome + "\",\"duracaoMinutos\":30,\"preco\":40.00"
                + (categoriaId == null ? "" : ",\"categoriaId\":" + categoriaId)
                + (profissionalId == null ? "" : ",\"profissionalIds\":[" + profissionalId + "]") + "}";
    }

    private CategoriaServico salvar(Unidade unidade, String nome, int ordem, boolean ativa) {
        CategoriaServico categoria = new CategoriaServico(unidade, nome);
        categoria.atualizar(nome, null, ordem);
        categoria.setAtiva(ativa);
        return categorias.save(categoria);
    }

    private ResultActions criar(Unidade unidade, String corpo) throws Exception {
        return enviar(post("/api/unidades/{id}/categorias", unidade.getId()), administradorDa(unidade.getId()), corpo);
    }

    private ResultActions enviar(MockHttpServletRequestBuilder requisicao, RequestPostProcessor quem,
                                 String corpo) throws Exception {
        return mvc.perform(requisicao.with(quem).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private long idDe(String json) {
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }
}
