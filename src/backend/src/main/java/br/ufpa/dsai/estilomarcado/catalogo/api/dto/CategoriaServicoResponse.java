package br.ufpa.dsai.estilomarcado.catalogo.api.dto;

import br.ufpa.dsai.estilomarcado.catalogo.model.CategoriaServico;

/**
 * Categoria de servico retornada pela API administrativa.
 */
public record CategoriaServicoResponse(Long id, Long unidadeId, String nome, String descricao,
                                       int ordem, boolean ativa) {

    public static CategoriaServicoResponse from(CategoriaServico categoria) {
        return new CategoriaServicoResponse(categoria.getId(), categoria.getUnidade().getId(),
                categoria.getNome(), categoria.getDescricao(), categoria.getOrdem(), categoria.isAtiva());
    }
}
