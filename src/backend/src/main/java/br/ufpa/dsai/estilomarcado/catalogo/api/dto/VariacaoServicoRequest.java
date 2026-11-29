package br.ufpa.dsai.estilomarcado.catalogo.api.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.*;

/**
 * Corpo de criacao ou atualizacao de uma variacao de servico.
 *
 * @param intervaloMinutos pausa depois do atendimento; ausente equivale a 0
 * @param ordem posicao de exibicao (0 a 999); ausente equivale a 0
 * @param indicadoPara tipo de cabelo para o qual a variacao e indicada
 * @param manutencao cuidado ou retoque que a variacao pede
 */
public record VariacaoServicoRequest(
        @NotBlank(message = "nome e obrigatorio")
        @Size(min = 2, max = 80, message = "nome deve ter entre 2 e 80 caracteres")
        String nome,

        @NotNull(message = "preco e obrigatorio")
        @DecimalMin(value = "0.00", message = "preco nao pode ser negativo")
        @Digits(integer = 10, fraction = 2, message = "preco deve ter no maximo 2 casas decimais")
        BigDecimal preco,

        @NotNull(message = "duracaoMinutos e obrigatoria")
        @Positive(message = "duracaoMinutos deve ser maior que zero")
        Integer duracaoMinutos,

        @PositiveOrZero(message = "intervaloMinutos nao pode ser negativo")
        Integer intervaloMinutos,

        @Size(max = 1000, message = "descricao deve ter no maximo 1000 caracteres")
        String descricao,

        @Min(value = 0, message = "ordem deve estar entre 0 e 999")
        @Max(value = 999, message = "ordem deve estar entre 0 e 999")
        Integer ordem,

        @Size(max = 300, message = "indicadoPara deve ter no maximo 300 caracteres")
        String indicadoPara,

        @Size(max = 300, message = "manutencao deve ter no maximo 300 caracteres")
        String manutencao) {
}
