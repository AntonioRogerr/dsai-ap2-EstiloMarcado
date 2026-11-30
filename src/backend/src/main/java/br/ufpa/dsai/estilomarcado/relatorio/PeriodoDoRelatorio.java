package br.ufpa.dsai.estilomarcado.relatorio;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Intervalo fechado de dias locais da filial pedido ao relatorio de
 * comparecimento. Valida o tamanho e divide o intervalo em faixas.
 */
public record PeriodoDoRelatorio(LocalDate de, LocalDate ate) {

    public static final int MAXIMO_DIAS = 366;

    public PeriodoDoRelatorio {
        if (de == null || ate == null) {
            throw new IllegalArgumentException("informe o periodo com de e ate");
        }
        if (de.isAfter(ate)) {
            throw new IllegalArgumentException("o inicio do periodo deve ser anterior ou igual ao fim");
        }
        if (ChronoUnit.DAYS.between(de, ate) + 1 > MAXIMO_DIAS) {
            throw new IllegalArgumentException("periodo de ate " + MAXIMO_DIAS + " dias");
        }
    }

    /** Numero de dias do periodo, contando os dois limites. */
    public long dias() {
        return ChronoUnit.DAYS.between(de, ate) + 1;
    }

    /** Periodo de mesmo tamanho que termina na vespera de {@code de}, para comparacao. */
    public PeriodoDoRelatorio anterior() {
        return new PeriodoDoRelatorio(de.minusDays(dias()), de.minusDays(1));
    }

    /** Faixa da visao por periodo, ja cortada pelos limites do relatorio. */
    public record Faixa(LocalDate inicio, LocalDate fim) {
        boolean contem(LocalDate dia) {
            return !dia.isBefore(inicio) && !dia.isAfter(fim);
        }
    }

    /** Todas as faixas do periodo, em ordem, inclusive as que ficarem sem atendimento. */
    public List<Faixa> faixas(Agrupamento agrupamento) {
        List<Faixa> faixas = new ArrayList<>();
        LocalDate inicio = agrupamento.inicioDaFaixa(de);
        while (!inicio.isAfter(ate)) {
            LocalDate fim = agrupamento.fimDaFaixa(inicio);
            faixas.add(new Faixa(inicio.isBefore(de) ? de : inicio, fim.isAfter(ate) ? ate : fim));
            inicio = fim.plusDays(1);
        }
        return faixas;
    }
}
