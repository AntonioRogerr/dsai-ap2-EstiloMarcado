package br.ufpa.dsai.estilomarcado.relatorio;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Visao e filtro por categoria sobre a fixture de {@link CenarioDeRelatorio}:
 * Corte fica na categoria Cabelo e Barba fica sem categoria.
 */
class CategoriaNoRelatorioTest extends CenarioDeRelatorio {

    private long cabelo;

    @BeforeEach
    void montar() throws Exception {
        montarFixture();
        cabelo = categoria(centro, "Cabelo", true);
        categoria(centro, "Estética", false);
        jdbc.update("update servico set categoria_id = ? where id = ?", cabelo, centro.corte().getId());
    }

    @Test
    void porCategoriaComSemCategoriaPorUltimo() throws Exception {
        como(centro.recepcao(), consulta()).andExpect(status().isOk())
                .andExpect(jsonPath("$.porCategoria.length()").value(2))
                .andExpect(jsonPath("$.porCategoria[0].id").value(cabelo))
                .andExpect(jsonPath("$.porCategoria[0].nome").value("Cabelo"))
                .andExpect(jsonPath("$.porCategoria[0].indicadores.realizados").value(2))
                .andExpect(jsonPath("$.porCategoria[0].indicadores.faltas").value(4))
                .andExpect(jsonPath("$.porCategoria[0].indicadores.cancelados").value(1))
                .andExpect(jsonPath("$.porCategoria[1].id").value(0))
                .andExpect(jsonPath("$.porCategoria[1].nome").value("Sem categoria"))
                .andExpect(jsonPath("$.porCategoria[1].indicadores.pendentes").value(1));
    }

    @Test
    void categoriasDaFilialIncluemAsInativasParaOFiltro() throws Exception {
        long norteCabelo = categoria(norte, "Cabelo", true);
        como(centro.recepcao(), consulta()).andExpect(status().isOk())
                .andExpect(jsonPath("$.categorias.length()").value(2))
                .andExpect(jsonPath("$.categorias[0].nome").value("Cabelo"))
                .andExpect(jsonPath("$.categorias[1].nome").value("Estética"))
                .andExpect(jsonPath("$.categorias[?(@.id == " + norteCabelo + ")]").isEmpty());
    }

    @Test
    void filtroPorCategoriaRecortaTodasAsVisoes() throws Exception {
        como(centro.admin(), consulta().param("categoriaId", String.valueOf(cabelo))).andExpect(status().isOk())
                .andExpect(jsonPath("$.categoriaId").value(cabelo))
                .andExpect(jsonPath("$.total.realizados").value(2))
                .andExpect(jsonPath("$.total.faltas").value(4))
                .andExpect(jsonPath("$.total.pendentes").value(0))
                .andExpect(jsonPath("$.porServico.length()").value(1))
                .andExpect(jsonPath("$.porServico[0].nome").value("Corte"))
                .andExpect(jsonPath("$.porCategoria.length()").value(1));
        como(centro.admin(), get("/api/unidades/{u}/relatorios/comparecimento/faltas-recorrentes",
                centro.unidade().getId()).param("de", "2026-10-01").param("ate", "2026-10-31")
                .param("categoriaId", String.valueOf(cabelo)))
                .andExpect(jsonPath("$.clientes[0].nome").value("Joana"))
                .andExpect(jsonPath("$.clientes[0].faltas").value(3));
    }

    @Test
    void categoriaDeOutraFilial404() throws Exception {
        long deOutraFilial = categoria(norte, "Unhas", true);
        como(centro.admin(), consulta().param("categoriaId", String.valueOf(deOutraFilial)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensagem").value("categoria nao encontrada"));
    }

    @Test
    void moverOServicoDeCategoriaLevaOHistoricoJunto() throws Exception {
        long barbearia = categoria(centro, "Barbearia", true);
        jdbc.update("update servico set categoria_id = ? where id = ?", barbearia, barba.getId());
        como(centro.admin(), consulta()).andExpect(jsonPath("$.porCategoria.length()").value(2))
                .andExpect(jsonPath("$.porCategoria[0].nome").value("Barbearia"))
                .andExpect(jsonPath("$.porCategoria[0].indicadores.realizados").value(2))
                .andExpect(jsonPath("$.porCategoria[?(@.id == 0)]").isEmpty());
    }

    @Test
    void periodoAnteriorTambemTemACategoria() throws Exception {
        como(centro.admin(), get("/api/unidades/{u}/relatorios/comparecimento", centro.unidade().getId())
                .param("de", "2026-10-12").param("ate", "2026-10-18"))
                .andExpect(jsonPath("$.periodoAnterior.porCategoria[0].nome").value("Cabelo"))
                .andExpect(jsonPath("$.periodoAnterior.porCategoria[0].indicadores.faltas").value(3));
    }

    @Test
    void csvPorCategoria() throws Exception {
        byte[] arquivo = como(centro.admin(), get("/api/unidades/{u}/relatorios/comparecimento/exportacao",
                centro.unidade().getId()).param("visao", "CATEGORIA").param("de", "2026-10-01")
                .param("ate", "2026-10-31")).andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"comparecimento-categoria-2026-10-01-a-2026-10-31.csv\""))
                .andReturn().getResponse().getContentAsByteArray();
        String[] linhas = new String(arquivo, 3, arquivo.length - 3, StandardCharsets.UTF_8).split("\r\n");
        assertEquals("Categoria", linhas[0].split(";")[0]);
        assertEquals("Cabelo;2;4;0;1;1;33,3;66,7;100,0", linhas[1]);
        assertEquals("Sem categoria;2;0;1;0;0;100,0;0,0;66,7", linhas[2]);
        assertEquals("Total;4;4;1;1;1;50,0;50,0;88,9", linhas[3]);
    }

    private MockHttpServletRequestBuilder consulta() {
        return get("/api/unidades/{u}/relatorios/comparecimento", centro.unidade().getId())
                .param("de", "2026-10-01").param("ate", "2026-10-31");
    }

    private long categoria(Equipe equipe, String nome, boolean ativa) {
        return jdbc.queryForObject("insert into categoria_servico(unidade_id, nome, ativa) values (?, ?, ?) returning id",
                Long.class, equipe.unidade().getId(), nome, ativa);
    }
}
