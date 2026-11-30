package br.ufpa.dsai.estilomarcado.catalogo.condicao;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/** Condicoes proprias de um profissional; campo ausente volta ao valor do servico. */
public record CondicaoProfissionalRequest(
        @DecimalMin(value = "0.00", message = "preco nao pode ser negativo")
        @Digits(integer = 10, fraction = 2, message = "preco deve ter no maximo 2 casas decimais")
        BigDecimal preco,

        @Positive(message = "duracaoMinutos deve ser maior que zero")
        Integer duracaoMinutos,

        @PositiveOrZero(message = "intervaloMinutos nao pode ser negativo")
        Integer intervaloMinutos) {

    boolean vazia() {
        return preco == null && duracaoMinutos == null && intervaloMinutos == null;
    }
}
