package br.ufpa.dsai.estilomarcado.catalogo.api.dto;

import java.math.BigDecimal;

/**
 * Resumo de um profissional habilitado, exibido na resposta do servico, com o
 * preco e a duracao que valem quando ele atende.
 */
public record ProfissionalResumo(Long id, String nome, boolean ativo, BigDecimal preco, int duracaoMinutos) {
}
