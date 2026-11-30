package br.ufpa.dsai.estilomarcado.relatorio;

import java.math.BigDecimal;

/**
 * Clientes que faltaram no periodo e o que fizeram depois da ultima falta:
 * voltaram (atendimento realizado), reagendaram (so tem atendimento marcado)
 * ou ficaram sem retorno. A taxa de retorno conta so quem voltou.
 */
public record RetornoDepoisDaFalta(long clientes, long voltaram, long reagendaram, long semRetorno,
                                  BigDecimal taxaRetorno) {

    public static final RetornoDepoisDaFalta ZERO = de(0, 0, 0);

    /** Monta a linha a partir dos clientes que faltaram, dos que voltaram e dos que so reagendaram. */
    public static RetornoDepoisDaFalta de(long clientes, long voltaram, long reagendaram) {
        if (voltaram < 0 || reagendaram < 0 || voltaram + reagendaram > clientes) {
            throw new IllegalArgumentException("contagens de retorno inconsistentes");
        }
        return new RetornoDepoisDaFalta(clientes, voltaram, reagendaram, clientes - voltaram - reagendaram,
                Indicadores.fracao(voltaram, clientes));
    }

    public RetornoDepoisDaFalta somar(RetornoDepoisDaFalta outro) {
        return de(clientes + outro.clientes, voltaram + outro.voltaram, reagendaram + outro.reagendaram);
    }
}
