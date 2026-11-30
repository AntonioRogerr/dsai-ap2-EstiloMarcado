package br.ufpa.dsai.estilomarcado.catalogo.api.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Catalogo agendavel de uma filial, agrupado por categoria ativa. Servicos sem
 * categoria, ou de categoria inativa, vem em {@code semCategoria}.
 */
public record CatalogoPublicoResponse(Long unidadeId, List<Categoria> categorias, List<Servico> semCategoria) {

    public record Categoria(Long id, String nome, String descricao, List<Servico> servicos) {
    }

    /**
     * {@code preco} e o do servico; {@code precoMinimo} e {@code precoMaximo}
     * vao do menor ao maior preco efetivo entre os profissionais ativos dele.
     */
    public record Servico(Long id, String nome, String descricao, BigDecimal preco, BigDecimal precoMinimo,
                          BigDecimal precoMaximo, int duracaoMinutos, List<Variacao> variacoes) {
    }

    /** {@code capa} e nula quando a variacao nao tem fotos. */
    public record Variacao(Long id, String nome, String descricao, BigDecimal preco, int duracaoMinutos,
                           String indicadoPara, String manutencao, CapaResponse capa) {
    }
}
