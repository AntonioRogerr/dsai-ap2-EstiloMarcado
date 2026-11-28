package br.ufpa.dsai.estilomarcado.estabelecimento;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import br.ufpa.dsai.estilomarcado.estabelecimento.service.ConsultaFiliaisInvalidaException;
import br.ufpa.dsai.estilomarcado.estabelecimento.service.TermoDeBusca;

class TermoDeBuscaTest {

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void semTermoDevolveVazio(String busca) {
        assertEquals("", TermoDeBusca.normalizar(busca));
    }

    @Test
    void tiraAcentosEMaiusculasEAparaAsPontas() {
        assertEquals("degrade", TermoDeBusca.normalizar("  Degradê "));
        assertEquals("coloracao e escova", TermoDeBusca.normalizar("COLORAÇÃO e Escova"));
    }

    @Test
    void aceitaOsLimitesDe2E80Caracteres() {
        assertEquals("ab", TermoDeBusca.normalizar("ab"));
        assertEquals("a".repeat(80), TermoDeBusca.normalizar("a".repeat(80)));
    }

    @Test
    void controlesNasPontasSaoAparadosComoEspacos() {
        assertEquals("corte", TermoDeBusca.normalizar("corte\u0000"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"a", " b ", "cor\u0000te", "barba\nfeita"})
    void recusaTermoCurtoOuComCaractereDeControleNoMeio(String busca) {
        var erro = assertThrows(ConsultaFiliaisInvalidaException.class, () -> TermoDeBusca.normalizar(busca));
        assertEquals("busca", erro.getCampo());
    }

    @Test
    void recusaTermoComMaisDe80Caracteres() {
        assertThrows(ConsultaFiliaisInvalidaException.class, () -> TermoDeBusca.normalizar("a".repeat(81)));
    }
}
