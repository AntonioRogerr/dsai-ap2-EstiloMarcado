package br.ufpa.dsai.estilomarcado.catalogo.api.dto;

import java.math.BigDecimal;

import br.ufpa.dsai.estilomarcado.catalogo.model.VariacaoServico;

/**
 * Variacao de servico retornada pela API, com as recomendacoes e a foto de
 * capa ({@code null} quando a variacao nao tem fotos).
 */
public record VariacaoServicoResponse(Long id, Long servicoId, String nome, String descricao,
                                      BigDecimal preco, int duracaoMinutos, Integer intervaloMinutos,
                                      int ordem, boolean ativa, String indicadoPara, String manutencao,
                                      CapaResponse capa) {

    public static VariacaoServicoResponse from(VariacaoServico variacao) {
        return from(variacao, null);
    }

    public static VariacaoServicoResponse from(VariacaoServico variacao, CapaResponse capa) {
        return new VariacaoServicoResponse(variacao.getId(), variacao.getServico().getId(),
                variacao.getNome(), variacao.getDescricao(), variacao.getPreco(),
                variacao.getDuracaoMinutos(), variacao.getIntervaloMinutos(),
                variacao.getOrdem(), variacao.isAtiva(), variacao.getIndicadoPara(), variacao.getManutencao(), capa);
    }
}
