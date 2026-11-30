package br.ufpa.dsai.estilomarcado.catalogo.condicao;

import java.math.BigDecimal;

import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;

/**
 * Preco, duracao e intervalo que valem para um profissional num servico: os
 * dele quando definidos, os do servico nos demais campos. {@code proprias}
 * diz se algum campo veio do profissional.
 */
public record CondicoesEfetivas(BigDecimal preco, int duracaoMinutos, int intervaloMinutos, boolean proprias) {

    /** Condicoes do servico, sem nada proprio do profissional. */
    public static CondicoesEfetivas doServico(Servico servico) {
        return combinar(servico, null);
    }

    /** Combina campo a campo: o do profissional, quando existe, sobrepoe o do servico. */
    public static CondicoesEfetivas combinar(Servico servico, CondicaoProfissionalServico condicao) {
        int intervaloDoServico = servico.getIntervaloMinutos() == null ? 0 : servico.getIntervaloMinutos();
        if (condicao == null) {
            return new CondicoesEfetivas(servico.getPreco(), servico.getDuracaoMinutos(), intervaloDoServico, false);
        }
        return new CondicoesEfetivas(
                condicao.getPreco() != null ? condicao.getPreco() : servico.getPreco(),
                condicao.getDuracaoMinutos() != null ? condicao.getDuracaoMinutos() : servico.getDuracaoMinutos(),
                condicao.getIntervaloMinutos() != null ? condicao.getIntervaloMinutos() : intervaloDoServico,
                true);
    }
}
