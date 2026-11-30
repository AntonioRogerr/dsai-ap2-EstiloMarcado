package br.ufpa.dsai.estilomarcado.relatorio;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Contagens de comparecimento de uma linha do relatorio e as taxas derivadas.
 * As taxas so consideram atendimentos com resultado registrado; sem nenhum, a
 * taxa e nula (zero registros nao e 0% nem 100%).
 */
public record Indicadores(long realizados, long faltas, long pendentes, long futuros, long cancelados,
                          BigDecimal taxaComparecimento, BigDecimal taxaFaltas, BigDecimal coberturaRegistro) {

    public static final Indicadores ZERO = de(0, 0, 0, 0, 0);

    /** Monta a linha calculando as taxas a partir das contagens. */
    public static Indicadores de(long realizados, long faltas, long pendentes, long futuros, long cancelados) {
        long registrados = realizados + faltas;
        return new Indicadores(realizados, faltas, pendentes, futuros, cancelados,
                fracao(realizados, registrados), fracao(faltas, registrados),
                fracao(registrados, registrados + pendentes));
    }

    public Indicadores somar(Indicadores outro) {
        return de(realizados + outro.realizados, faltas + outro.faltas, pendentes + outro.pendentes,
                futuros + outro.futuros, cancelados + outro.cancelados);
    }

    /** Atendimentos com resultado: a base das taxas. */
    public long registrados() {
        return realizados + faltas;
    }

    /** Todos os atendimentos contados na linha, inclusive cancelados e futuros. */
    public long total() {
        return registrados() + pendentes + futuros + cancelados;
    }

    /** Fracao de 0 a 1 com 4 casas, arredondada meio para cima; nula sem denominador. */
    static BigDecimal fracao(long parte, long todo) {
        if (todo <= 0) {
            return null;
        }
        return BigDecimal.valueOf(parte).divide(BigDecimal.valueOf(todo), 4, RoundingMode.HALF_UP);
    }
}
