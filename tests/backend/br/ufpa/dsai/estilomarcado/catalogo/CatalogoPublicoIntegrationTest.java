package br.ufpa.dsai.estilomarcado.catalogo;

import static br.ufpa.dsai.estilomarcado.catalogo.AcessoDeTeste.administradorDa;
import static br.ufpa.dsai.estilomarcado.catalogo.AcessoDeTeste.cliente;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import br.ufpa.dsai.estilomarcado.catalogo.model.*;
import br.ufpa.dsai.estilomarcado.catalogo.repository.*;

/**
 * Busca publica do catalogo de uma filial, e a descoberta de filiais pelo
 * catalogo, contra um PostgreSQL real com a extensao unaccent da V16.
 */
@Testcontainers
class CatalogoPublicoIntegrationTest extends ApiDoCatalogoTeste {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired CategoriaServicoRepository categorias;
    @Autowired VariacaoServicoRepository variacoes;
    @Autowired ServicoRepository servicos;

    /**
     * Centro: Barba (ordem 0) > Barba completa; Cabelo (ordem 1) > Corte com
     * Degradê, Social e Infantil inativa; Estética inativa > Hidratação, que
     * aparece sem categoria; Massagem sem profissional e Pintura inativa nao
     * aparecem. Norte tem um Corte que nunca entra no catalogo do Centro.
     */
    @BeforeEach
    void catalogo() throws Exception {
        // Filiais de testes anteriores saem da descoberta, que lista todas as ativas.
        jdbc.update("UPDATE unidade SET ativa = false WHERE id NOT IN (?, ?)", centro.getId(), norte.getId());
        long cabelo = categoria(centro, "Cabelo", 1, true);
        long barba = categoria(centro, "Barba", 0, true);
        long estetica = categoria(centro, "Estética", 2, false);

        long corte = servicoAgendavel(centro, "Corte", cabelo);
        variacao(corte, "Social", 2, true);
        variacao(corte, "Degradê", 1, true);
        variacao(corte, "Infantil", 0, false);
        servicoAgendavel(centro, "Barba completa", barba);
        servicoAgendavel(centro, "Hidratação", estetica);
        enviar(post("/api/unidades/{id}/servicos", centro.getId()), administradorDa(centro.getId()),
                servico("Massagem", cabelo, null)).andExpect(status().isCreated());
        jdbc.update("UPDATE servico SET ativo = false WHERE id = ?", servicoAgendavel(centro, "Pintura", cabelo));

        servicoAgendavel(norte, "Corte", null);
    }

    @Test
    void semBuscaAgrupaPorCategoriaAtivaNaOrdemESoMostraOQueEAgendavel() throws Exception {
        consultar(null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unidadeId").value(centro.getId()))
                .andExpect(jsonPath("$.categorias[*].nome").value(contains("Barba", "Cabelo")))
                .andExpect(jsonPath("$.categorias[1].servicos[*].nome").value(contains("Corte")))
                .andExpect(jsonPath("$.categorias[1].servicos[0].variacoes[*].nome").value(contains("Degradê", "Social")))
                .andExpect(jsonPath("$.categorias[1].servicos[0].variacoes[0].preco").value(50.0))
                .andExpect(jsonPath("$.semCategoria[*].nome").value(contains("Hidratação")));
    }

    @Test
    void buscaSemAcentoPelaVariacaoTrazOServicoSoComElaNaCategoria() throws Exception {
        consultar("DEGRADE")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categorias[*].nome").value(contains("Cabelo")))
                .andExpect(jsonPath("$.categorias[0].servicos[0].variacoes[*].nome").value(contains("Degradê")))
                .andExpect(jsonPath("$.semCategoria").value(empty()));
    }

    @Test
    void buscaPelaCategoriaOuPeloServicoTrazTodasAsVariacoesAtivas() throws Exception {
        for (String termo : new String[] {"cabelo", "cort"}) {
            consultar(termo)
                    .andExpect(jsonPath("$.categorias[*].nome").value(contains("Cabelo")))
                    .andExpect(jsonPath("$.categorias[0].servicos[0].variacoes[*].nome")
                            .value(contains("Degradê", "Social")));
        }
    }

    @Test
    void servicoDeCategoriaInativaEEncontradoPeloNomeMasNaoPeloDaCategoria() throws Exception {
        consultar("hidratacao").andExpect(jsonPath("$.semCategoria[*].nome").value(contains("Hidratação")));
        consultar("estetica")
                .andExpect(jsonPath("$.categorias").value(empty()))
                .andExpect(jsonPath("$.semCategoria").value(empty()));
    }

    @Test
    void naoEncontraVariacaoInativaNemServicoForaDoCatalogoAgendavel() throws Exception {
        for (String termo : new String[] {"infantil", "massagem", "pintura"}) {
            consultar(termo)
                    .andExpect(jsonPath("$.categorias").value(empty()))
                    .andExpect(jsonPath("$.semCategoria").value(empty()));
        }
    }

    @Test
    void variacaoMostraCapaERecomendacoesNoCatalogo() throws Exception {
        long degrade = jdbc.queryForObject("select v.id from variacao_servico v join servico s on s.id = v.servico_id"
                + " where s.unidade_id = ? and v.nome = 'Degradê'", Long.class, centro.getId());
        jdbc.update("update variacao_servico set indicado_para = 'cabelos lisos', manutencao = 'a cada 3 semanas'"
                + " where id = ?", degrade);
        long capa = jdbc.queryForObject("insert into foto_variacao(variacao_id, arquivo, tipo_conteudo, tamanho_bytes,"
                + " largura, altura, texto_alternativo, capa) values (?, ?, 'image/png', 10, 300, 300,"
                + " 'Degradê visto de lado', true) returning id", Long.class, degrade, "c" + "0".repeat(31));
        jdbc.update("insert into foto_variacao(variacao_id, arquivo, tipo_conteudo, tamanho_bytes, largura, altura,"
                + " texto_alternativo, ordem) values (?, ?, 'image/png', 10, 300, 300, 'Outra foto', 1)",
                degrade, "d" + "0".repeat(31));

        consultar("degrade")
                .andExpect(jsonPath("$.categorias[0].servicos[0].variacoes.length()").value(1))
                .andExpect(jsonPath("$.categorias[0].servicos[0].variacoes[0].capa.url")
                        .value("/api/fotos/" + capa + "/conteudo"))
                .andExpect(jsonPath("$.categorias[0].servicos[0].variacoes[0].capa.textoAlternativo")
                        .value("Degradê visto de lado"))
                .andExpect(jsonPath("$.categorias[0].servicos[0].variacoes[0].indicadoPara").value("cabelos lisos"));
        consultar("social").andExpect(jsonPath("$.categorias[0].servicos[0].variacoes[0].capa").value(nullValue()));
    }

    @Test
    void visitanteSemLoginConsultaOCatalogo() throws Exception {
        mvc.perform(get("/api/unidades/{id}/catalogo", centro.getId()).param("busca", "social"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categorias[0].servicos[0].variacoes[*].nome").value(contains("Social")));
    }

    @Test
    void termoInvalidoResponde400EFilialInexistenteOuInativaResponde404() throws Exception {
        consultar("x").andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.busca").exists());
        mvc.perform(get("/api/unidades/{id}/catalogo", 999_999).with(cliente())).andExpect(status().isNotFound());

        centro.setAtiva(false);
        unidades.save(centro);
        consultar(null).andExpect(status().isNotFound());
    }

    @Test
    void descobertaEncontraAFilialPelaVariacaoCategoriaOuServicoSemAcento() throws Exception {
        for (String termo : new String[] {"degrade", "CABELO", "barba compl"}) {
            filiais(termo)
                    .andExpect(jsonPath("$.itens[*].id", hasItem(centro.getId().intValue())))
                    .andExpect(jsonPath("$.itens[*].id", not(hasItem(norte.getId().intValue()))));
        }
        filiais("cort").andExpect(jsonPath("$.itens[*].id",
                hasItems(centro.getId().intValue(), norte.getId().intValue())));
    }

    @Test
    void descobertaNaoUsaItemInativoNemServicoForaDoCatalogoAgendavel() throws Exception {
        for (String termo : new String[] {"infantil", "massagem", "pintura", "estetica"}) {
            filiais(termo).andExpect(jsonPath("$.itens[*].id", not(hasItem(centro.getId().intValue()))));
        }
    }

    @Test
    void descobertaPeloNomeDaFilialContinuaFuncionandoSemCorrespondenciaNoCatalogo() throws Exception {
        filiais("unidade centro")
                .andExpect(jsonPath("$.itens[*].id", hasItem(centro.getId().intValue())))
                .andExpect(jsonPath(correspondenciasDo(centro.getId())).value(empty()));
    }

    @Test
    void descobertaDizQualItemDoCatalogoCasouComABusca() throws Exception {
        filiais("degrade").andExpect(jsonPath(correspondenciasDo(centro.getId())).value(contains("Corte · Degradê")));
        filiais("cabelo").andExpect(jsonPath(correspondenciasDo(centro.getId())).value(contains("Cabelo")));
        filiais("cort").andExpect(jsonPath(correspondenciasDo(centro.getId())).value(contains("Corte")));
        filiais("barba").andExpect(jsonPath(correspondenciasDo(centro.getId()))
                .value(contains("Barba", "Barba completa")));
    }

    @Test
    void semBuscaNenhumaFilialTrazCorrespondencias() throws Exception {
        mvc.perform(get("/api/filiais/publicas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(correspondenciasDo(centro.getId())).value(empty()));
    }

    private static String correspondenciasDo(Long filialId) {
        return "$.itens[?(@.id == " + filialId + ")].correspondencias[*]";
    }

    private ResultActions filiais(String busca) throws Exception {
        return mvc.perform(get("/api/filiais/publicas").param("busca", busca).param("tamanho", "24"))
                .andExpect(status().isOk());
    }

    private ResultActions consultar(String busca) throws Exception {
        var requisicao = get("/api/unidades/{id}/catalogo", centro.getId()).with(cliente());
        return mvc.perform(busca == null ? requisicao : requisicao.param("busca", busca));
    }

    private long categoria(Unidade unidade, String nome, int ordem, boolean ativa) {
        CategoriaServico categoria = new CategoriaServico(unidade, nome);
        categoria.atualizar(nome, null, ordem);
        categoria.setAtiva(ativa);
        return categorias.save(categoria).getId();
    }

    private void variacao(long servicoId, String nome, int ordem, boolean ativa) {
        VariacaoServico variacao = new VariacaoServico(servicos.findById(servicoId).orElseThrow(), nome,
                new BigDecimal("50.00"), 40);
        variacao.atualizar(nome, null, new BigDecimal("50.00"), 40, null, ordem);
        variacao.setAtiva(ativa);
        variacoes.save(variacao);
    }
}
