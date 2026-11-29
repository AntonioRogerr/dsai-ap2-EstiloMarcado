package br.ufpa.dsai.estilomarcado.catalogo.foto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Edicao de uma foto ja enviada: texto alternativo e posicao. */
public record FotoVariacaoRequest(
        @NotBlank(message = "textoAlternativo e obrigatorio")
        @Size(min = 3, max = 200, message = "textoAlternativo deve ter entre 3 e 200 caracteres")
        String textoAlternativo,

        @NotNull(message = "ordem e obrigatoria")
        @Min(value = 0, message = "ordem deve estar entre 0 e 999")
        @Max(value = 999, message = "ordem deve estar entre 0 e 999")
        Integer ordem) {
}
