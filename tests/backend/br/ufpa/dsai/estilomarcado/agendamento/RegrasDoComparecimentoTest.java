package br.ufpa.dsai.estilomarcado.agendamento;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import br.ufpa.dsai.estilomarcado.agendamento.model.AtendimentoStatus;

/** Regras do comparecimento que nao dependem de banco nem de sessao. */
class RegrasDoComparecimentoTest {

    @ParameterizedTest(name = "{0} em {1} -> ontem {2}")
    @CsvSource({
            "2026-10-06T03:30:00Z, America/Sao_Paulo, 2026-10-05",
            "2026-10-06T03:30:00Z, America/Manaus, 2026-10-04",
            "2026-10-06T02:59:59Z, America/Sao_Paulo, 2026-10-04",
            "2026-10-06T03:00:00Z, America/Sao_Paulo, 2026-10-05",
            "2026-10-06T05:00:00Z, America/Rio_Branco, 2026-10-05",
            "2026-10-06T01:30:00Z, America/Noronha, 2026-10-04",
            "2027-01-01T03:00:00Z, America/Sao_Paulo, 2026-12-31",
            "2027-01-01T02:00:00Z, America/Sao_Paulo, 2026-12-30",
            "2028-03-01T12:00:00Z, America/Sao_Paulo, 2028-02-29",
            "2026-11-01T12:00:00Z, America/New_York, 2026-10-31"})
    void diaAnteriorNoFusoDaFilial(String agora, String fuso, String esperado) {
        assertEquals(LocalDate.parse(esperado), ComparecimentoService.diaAnterior(Instant.parse(agora), fuso));
    }

    @Test
    void periodoDeAteTrintaEUmDias() {
        LocalDate inicio = LocalDate.of(2026, 10, 1);
        assertDoesNotThrow(() -> ComparecimentoService.validarPeriodo(inicio, inicio));
        assertDoesNotThrow(() -> ComparecimentoService.validarPeriodo(inicio, inicio.plusDays(30)));
        assertThrows(IllegalArgumentException.class,
                () -> ComparecimentoService.validarPeriodo(inicio, inicio.plusDays(31)));
        assertThrows(IllegalArgumentException.class,
                () -> ComparecimentoService.validarPeriodo(inicio, inicio.minusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> ComparecimentoService.validarPeriodo(null, inicio));
        assertThrows(IllegalArgumentException.class, () -> ComparecimentoService.validarPeriodo(inicio, null));
    }

    @Test
    void janelaDosAtrasadosCabeNoPeriodoPermitido() {
        LocalDate ontem = LocalDate.of(2026, 10, 8);
        LocalDate de = ontem.minusDays(ComparecimentoService.DIAS_ATRASADOS - 1L);
        assertEquals(LocalDate.of(2026, 10, 2), de);
        assertDoesNotThrow(() -> ComparecimentoService.validarPeriodo(de, ontem));
    }

    @Test
    void textoOpcionalAparaEDescartaVazio() {
        assertNull(ComparecimentoService.textoOpcional(null, "observacao"));
        assertNull(ComparecimentoService.textoOpcional("   ", "observacao"));
        assertEquals("chegou cedo", ComparecimentoService.textoOpcional("  chegou cedo ", "observacao"));
        String limite = "a".repeat(ComparecimentoService.LIMITE_TEXTO);
        assertEquals(limite, ComparecimentoService.textoOpcional("  " + limite + "  ", "motivo"));
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> ComparecimentoService.textoOpcional(limite + "a", "motivo"));
        assertTrue(erro.getMessage().startsWith("motivo"), erro.getMessage());
    }

    @Test
    void tipoDoEventoSegueOResultado() {
        assertEquals("COMPARECIMENTO", ComparecimentoService.tipoDoRegistro(AtendimentoStatus.REALIZADO));
        assertEquals("FALTA", ComparecimentoService.tipoDoRegistro(AtendimentoStatus.NAO_COMPARECEU));
    }

    @ParameterizedTest
    @EnumSource(value = AtendimentoStatus.class, names = {"REALIZADO", "NAO_COMPARECEU"})
    void resultadosAceitos(AtendimentoStatus resultado) {
        assertDoesNotThrow(() -> ComparecimentoService.exigirResultado(resultado));
    }

    @ParameterizedTest
    @EnumSource(value = AtendimentoStatus.class, names = {"AGENDADO", "CONFIRMADO", "CANCELADO"})
    void estadosQueNaoSaoResultado(AtendimentoStatus status) {
        assertThrows(IllegalArgumentException.class, () -> ComparecimentoService.exigirResultado(status));
    }

    @Test
    void resultadoNuloERecusado() {
        assertThrows(IllegalArgumentException.class, () -> ComparecimentoService.exigirResultado(null));
    }
}
