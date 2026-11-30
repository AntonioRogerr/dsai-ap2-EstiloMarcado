package br.ufpa.dsai.estilomarcado.catalogo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.catalogo.api.dto.CatalogoPublicoResponse;
import br.ufpa.dsai.estilomarcado.catalogo.api.dto.CatalogoPublicoResponse.Servico;
import br.ufpa.dsai.estilomarcado.catalogo.repository.CatalogoPublicoRepository.Linha;

/** Agrupamento das linhas da consulta, sem banco. */
class CatalogoPublicoAgrupamentoTest {

    private static Linha linha(Long categoria, long servico, Long variacao) {
        return new Linha(categoria, categoria == null ? null : "Categoria " + categoria, null,
                servico, "Servico " + servico, null, BigDecimal.TEN, 30, new BigDecimal("8.00"), new BigDecimal("12.00"),
                variacao, variacao == null ? null : "Variacao " + variacao, null,
                variacao == null ? null : BigDecimal.ONE, variacao == null ? null : 15,
                null, null, null, null);
    }

    @Test
    void variacaoComCapaERecomendacoesLevaOsDoisParaAResposta() {
        Linha comCapa = new Linha(null, null, null, 50, "Corte", null, BigDecimal.TEN, 30, BigDecimal.TEN, BigDecimal.TEN,
                501L, "Degradê", null, BigDecimal.ONE, 40, "cabelos lisos", "retoque a cada 3 semanas",
                77L, "Degradê baixo visto de lado");

        var variacao = CatalogoPublicoService.agrupar(1L, List.of(comCapa, linha(null, 51, 502L)))
                .semCategoria().stream().flatMap(s -> s.variacoes().stream()).toList();

        assertEquals("cabelos lisos", variacao.get(0).indicadoPara());
        assertEquals("retoque a cada 3 semanas", variacao.get(0).manutencao());
        assertEquals("/api/fotos/77/conteudo", variacao.get(0).capa().url());
        assertEquals("Degradê baixo visto de lado", variacao.get(0).capa().textoAlternativo());
        assertEquals(null, variacao.get(1).capa());
    }

    @Test
    void servicoLevaAFaixaDePrecoEntreOsProfissionais() {
        Servico servico = CatalogoPublicoService.agrupar(1L, List.of(linha(null, 60, null))).semCategoria().get(0);

        assertEquals(0, BigDecimal.TEN.compareTo(servico.preco()));
        assertEquals(0, new BigDecimal("8.00").compareTo(servico.precoMinimo()));
        assertEquals(0, new BigDecimal("12.00").compareTo(servico.precoMaximo()));
    }

    @Test
    void semLinhasDevolveCatalogoVazio() {
        CatalogoPublicoResponse vazio = CatalogoPublicoService.agrupar(1L, List.of());

        assertEquals(1L, vazio.unidadeId());
        assertTrue(vazio.categorias().isEmpty());
        assertTrue(vazio.semCategoria().isEmpty());
    }

    @Test
    void juntaAsVariacoesDoServicoEOsServicosDaCategoriaNaOrdemDasLinhas() {
        CatalogoPublicoResponse catalogo = CatalogoPublicoService.agrupar(1L, List.of(
                linha(2L, 20, 201L), linha(2L, 20, 202L), linha(2L, 21, null),
                linha(1L, 10, 101L), linha(null, 30, null), linha(null, 31, 311L)));

        assertEquals(List.of(2L, 1L), catalogo.categorias().stream().map(c -> c.id()).toList());
        List<Servico> daPrimeira = catalogo.categorias().get(0).servicos();
        assertEquals(List.of(20L, 21L), daPrimeira.stream().map(Servico::id).toList());
        assertEquals(List.of(201L, 202L), daPrimeira.get(0).variacoes().stream().map(v -> v.id()).toList());
        assertTrue(daPrimeira.get(1).variacoes().isEmpty());
        assertEquals(List.of(30L, 31L), catalogo.semCategoria().stream().map(Servico::id).toList());
        assertEquals(15, catalogo.semCategoria().get(1).variacoes().get(0).duracaoMinutos());
    }

    @Test
    void servicoComVariacaoNulaNaoGanhaVariacaoVazia() {
        CatalogoPublicoResponse catalogo = CatalogoPublicoService.agrupar(1L, List.of(linha(null, 40, null)));

        assertEquals(0, catalogo.semCategoria().get(0).variacoes().size());
        assertEquals(0, BigDecimal.TEN.compareTo(catalogo.semCategoria().get(0).preco()));
    }
}
