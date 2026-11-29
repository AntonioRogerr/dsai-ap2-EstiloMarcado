package br.ufpa.dsai.estilomarcado.regressao;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class RelogioAjustavelTest {

    private static final Instant INICIO = Instant.parse("2026-10-01T12:00:00Z");

    @Test
    void comecaParadoNoInstanteInicialEmUtc() {
        RelogioAjustavel relogio = new RelogioAjustavel(INICIO);
        assertEquals(INICIO, relogio.instant());
        assertEquals(INICIO, relogio.instant());
        assertEquals(ZoneOffset.UTC, relogio.getZone());
    }

    @Test
    void avancaEVaiParaUmInstanteEVoltaAoInicioQuandoReiniciado() {
        RelogioAjustavel relogio = new RelogioAjustavel(INICIO);
        relogio.avancar(Duration.ofMinutes(90));
        assertEquals(Instant.parse("2026-10-01T13:30:00Z"), relogio.instant());
        relogio.irPara(Instant.parse("2026-10-05T13:05:00Z"));
        assertEquals(Instant.parse("2026-10-05T13:05:00Z"), relogio.instant());
        relogio.reiniciar();
        assertEquals(INICIO, relogio.instant());
    }

    @Test
    void naoTrocaDeFuso() {
        RelogioAjustavel relogio = new RelogioAjustavel(INICIO);
        assertThrows(UnsupportedOperationException.class, () -> relogio.withZone(ZoneOffset.ofHours(-3)));
    }
}
