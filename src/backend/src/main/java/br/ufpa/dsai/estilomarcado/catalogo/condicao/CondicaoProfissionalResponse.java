package br.ufpa.dsai.estilomarcado.catalogo.condicao;

import java.math.BigDecimal;

/**
 * Condicoes de um profissional habilitado: as efetivas (o que vale na agenda)
 * e as proprias (nulas quando o campo vem do servico).
 */
public record CondicaoProfissionalResponse(Long profissionalId, String profissionalNome, boolean profissionalAtivo,
                                           BigDecimal preco, int duracaoMinutos, int intervaloMinutos,
                                           BigDecimal precoProprio, Integer duracaoPropria,
                                           Integer intervaloProprio, boolean proprias) {
}
