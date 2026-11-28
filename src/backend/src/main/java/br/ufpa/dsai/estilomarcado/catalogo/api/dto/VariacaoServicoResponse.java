package br.ufpa.dsai.estilomarcado.catalogo.api.dto;

import java.math.BigDecimal;

import br.ufpa.dsai.estilomarcado.catalogo.model.VariacaoServico;

/**
 * Variacao de servico retornada pela API.
 */
public record VariacaoServicoResponse(Long id, Long servicoId, String nome, String descricao,
                                      BigDecimal preco, int duracaoMinutos, Integer intervaloMinutos,
                                      int ordem, boolean ativa) {

    public static VariacaoServicoResponse from(VariacaoServico variacao) {
        return new VariacaoServicoResponse(variacao.getId(), variacao.getServico().getId(),
                variacao.getNome(), variacao.getDescricao(), variacao.getPreco(),
                variacao.getDuracaoMinutos(), variacao.getIntervaloMinutos(),
                variacao.getOrdem(), variacao.isAtiva());
    }
}
