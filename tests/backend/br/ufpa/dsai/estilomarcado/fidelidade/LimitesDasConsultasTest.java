package br.ufpa.dsai.estilomarcado.fidelidade;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Bordas do periodo do impacto e do preco da simulacao, sem banco. */
class LimitesDasConsultasTest {

    static final LocalDate DIA = LocalDate.of(2026, 10, 1);

    @Test
    void periodoDeUmDiaAte92DiasContandoAsPontas() {
        assertDoesNotThrow(() -> ImpactoService.validarPeriodo(DIA, DIA));
        assertDoesNotThrow(() -> ImpactoService.validarPeriodo(DIA, DIA.plusDays(91)));
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> ImpactoService.validarPeriodo(DIA, DIA.plusDays(92)));
        assertEquals("periodo de ate 92 dias obrigatorio", erro.getMessage());
    }

    @Test
    void periodoInvertidoOuIncompletoERecusado() {
        assertThrows(IllegalArgumentException.class, () -> ImpactoService.validarPeriodo(DIA.plusDays(1), DIA));
        assertThrows(IllegalArgumentException.class, () -> ImpactoService.validarPeriodo(null, DIA));
        assertThrows(IllegalArgumentException.class, () -> ImpactoService.validarPeriodo(DIA, null));
    }

    @Test
    void periodoQueAtravessaOAnoContaOsDiasCertos() {
        LocalDate dezembro = LocalDate.of(2026, 12, 1);
        assertDoesNotThrow(() -> ImpactoService.validarPeriodo(dezembro, LocalDate.of(2027, 3, 2)));
        assertThrows(IllegalArgumentException.class,
                () -> ImpactoService.validarPeriodo(dezembro, LocalDate.of(2027, 3, 3)));
    }

    @ParameterizedTest(name = "preco {0} e aceito")
    @ValueSource(strings = {"0", "0.01", "59.90", "9999999999.99"})
    void precosAceitos(String preco) {
        assertDoesNotThrow(() -> SimulacaoService.validarPreco(new BigDecimal(preco)));
    }

    @ParameterizedTest(name = "preco {0} e recusado")
    @ValueSource(strings = {"-0.01", "10.001", "10000000000.00"})
    void precosRecusados(String preco) {
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> SimulacaoService.validarPreco(new BigDecimal(preco)));
        assertEquals("preco obrigatorio, de 0 a 9.999.999.999,99, com ate 2 casas", erro.getMessage());
    }

    @Test
    void precoAusenteERecusado() {
        assertThrows(IllegalArgumentException.class, () -> SimulacaoService.validarPreco(null));
    }
}
