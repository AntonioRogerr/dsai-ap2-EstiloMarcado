package br.ufpa.dsai.estilomarcado.catalogo.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Corpo de criacao ou atualizacao de uma categoria de servico.
 *
 * @param ordem posicao de exibicao (0 a 999); ausente equivale a 0
 */
public record CategoriaServicoRequest(
        @NotBlank(message = "nome e obrigatorio")
        @Size(min = 2, max = 80, message = "nome deve ter entre 2 e 80 caracteres")
        String nome,

        @Size(max = 500, message = "descricao deve ter no maximo 500 caracteres")
        String descricao,

        @Min(value = 0, message = "ordem deve estar entre 0 e 999")
        @Max(value = 999, message = "ordem deve estar entre 0 e 999")
        Integer ordem) {
}
