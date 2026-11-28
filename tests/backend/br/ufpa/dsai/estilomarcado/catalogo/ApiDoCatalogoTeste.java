package br.ufpa.dsai.estilomarcado.catalogo;

import static br.ufpa.dsai.estilomarcado.catalogo.AcessoDeTeste.administradorDa;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.*;

import com.jayway.jsonpath.JsonPath;

import br.ufpa.dsai.estilomarcado.catalogo.model.*;
import br.ufpa.dsai.estilomarcado.catalogo.repository.*;

/**
 * Base dos testes de API do catalogo: duas filiais novas por teste e helpers
 * para enviar JSON com um perfil e cadastrar servicos. Cada subclasse declara
 * o proprio PostgreSQL com {@code @Testcontainers}.
 */
@SpringBootTest
@AutoConfigureMockMvc
abstract class ApiDoCatalogoTeste {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired UnidadeRepository unidades;
    @Autowired ProfissionalRepository profissionais;

    Unidade centro;
    Unidade norte;

    @BeforeEach
    void filiais() {
        centro = unidades.save(new Unidade("Unidade Centro"));
        norte = unidades.save(new Unidade("Unidade Norte"));
    }

    ResultActions enviar(MockHttpServletRequestBuilder requisicao, RequestPostProcessor quem,
                         String corpo) throws Exception {
        return mvc.perform(requisicao.with(quem).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    long idDe(String json) {
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    String servico(String nome, Long categoriaId, Long profissionalId) {
        return "{\"nome\":\"" + nome + "\",\"duracaoMinutos\":30,\"preco\":40.00"
                + (categoriaId == null ? "" : ",\"categoriaId\":" + categoriaId)
                + (profissionalId == null ? "" : ",\"profissionalIds\":[" + profissionalId + "]") + "}";
    }

    /** Cadastra pela API um servico com um profissional ativo, ou seja, agendavel. */
    long servicoAgendavel(Unidade unidade, String nome, Long categoriaId) throws Exception {
        long profissional = profissionais.save(new Profissional("Profissional de " + nome, unidade)).getId();
        return idDe(enviar(post("/api/unidades/{id}/servicos", unidade.getId()), administradorDa(unidade.getId()),
                servico(nome, categoriaId, profissional))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }
}
