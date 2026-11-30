package br.ufpa.dsai.estilomarcado.relatorio;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

/** Tamanho das faixas da visao por periodo. A semana vai de segunda a domingo. */
public enum Agrupamento {
    DIA, SEMANA, MES;

    /** Primeiro dia da faixa que contem {@code dia}. */
    LocalDate inicioDaFaixa(LocalDate dia) {
        return switch (this) {
            case DIA -> dia;
            case SEMANA -> dia.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MES -> dia.withDayOfMonth(1);
        };
    }

    /** Ultimo dia da faixa que comeca em {@code inicio}. */
    LocalDate fimDaFaixa(LocalDate inicio) {
        return switch (this) {
            case DIA -> inicio;
            case SEMANA -> inicio.plusDays(6);
            case MES -> inicio.with(TemporalAdjusters.lastDayOfMonth());
        };
    }

    /** Converte o parametro da URL; vazio e nulo valem DIA. */
    public static Agrupamento doParametro(String valor) {
        if (valor == null || valor.isBlank()) {
            return DIA;
        }
        try {
            return valueOf(valor.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("agrupamento invalido: use DIA, SEMANA ou MES");
        }
    }
}
