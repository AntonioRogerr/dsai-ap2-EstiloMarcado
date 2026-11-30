package br.ufpa.dsai.estilomarcado.comparecimento;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import java.time.ZoneId;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import br.ufpa.dsai.estilomarcado.regressao.MatrizDeAcesso;

/**
 * Quem consulta os pendentes de ontem e os atrasados, e quem ve o painel do
 * cliente. A reserva da Joana com a Ana, no Centro, foi as 10:00 de segunda;
 * o relogio esta em terca, 09:00, entao ela e pendente do dia anterior.
 */
class PermissoesDosPendentesTest extends MatrizDeAcesso {

    @BeforeEach
    void terca() {
        RELOGIO.irPara(SEGUNDA.plusDays(1).atTime(9, 0).atZone(ZoneId.of("America/Sao_Paulo")).toInstant());
    }

    @ParameterizedTest(name = "{0} consulta {1} da filial: {2}")
    @CsvSource({
            "ANONIMO, dia-anterior, 401", "DONO, dia-anterior, 403", "OUTRO_CLIENTE, dia-anterior, 403",
            "PROFISSIONAL, dia-anterior, 403", "PROFISSIONAL_NORTE, dia-anterior, 403",
            "RECEPCAO, dia-anterior, 200", "ADMIN, dia-anterior, 200",
            "RECEPCAO_NORTE, dia-anterior, 404", "ADMIN_NORTE, dia-anterior, 404",
            "ANONIMO, atrasados, 401", "DONO, atrasados, 403", "OUTRO_CLIENTE, atrasados, 403",
            "PROFISSIONAL, atrasados, 403", "PROFISSIONAL_NORTE, atrasados, 403",
            "RECEPCAO, atrasados, 200", "ADMIN, atrasados, 200",
            "RECEPCAO_NORTE, atrasados, 404", "ADMIN_NORTE, atrasados, 404"})
    void pendentesDaFilial(String ator, String consulta, int esperado) throws Exception {
        assertEquals(esperado, responde(ator,
                get("/api/unidades/{u}/comparecimentos/pendentes/" + consulta, centro.unidade().getId())));
    }

    @ParameterizedTest(name = "{0} consulta {1} do painel: {2}")
    @CsvSource({
            "ANONIMO, dia-anterior, 401", "DONO, dia-anterior, 403", "OUTRO_CLIENTE, dia-anterior, 403",
            "PROFISSIONAL, dia-anterior, 200", "PROFISSIONAL_NORTE, dia-anterior, 200",
            "RECEPCAO, dia-anterior, 403", "ADMIN, dia-anterior, 403",
            "RECEPCAO_NORTE, dia-anterior, 403", "ADMIN_NORTE, dia-anterior, 403",
            "ANONIMO, atrasados, 401", "DONO, atrasados, 403", "OUTRO_CLIENTE, atrasados, 403",
            "PROFISSIONAL, atrasados, 200", "PROFISSIONAL_NORTE, atrasados, 200",
            "RECEPCAO, atrasados, 403", "ADMIN, atrasados, 403",
            "RECEPCAO_NORTE, atrasados, 403", "ADMIN_NORTE, atrasados, 403"})
    void pendentesDoPainel(String ator, String consulta, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, get("/api/painel/comparecimentos/pendentes/" + consulta)));
    }

    @Test
    void cadaProfissionalSoVeOsPropriosPendentes() throws Exception {
        como("PROFISSIONAL", get("/api/painel/comparecimentos/pendentes/dia-anterior"))
                .andExpect(jsonPath("$.itens.length()").value(1))
                .andExpect(jsonPath("$.itens[0].id").value(reservaDoDono));
        como("PROFISSIONAL_NORTE", get("/api/painel/comparecimentos/pendentes/dia-anterior"))
                .andExpect(jsonPath("$.itens.length()").value(0));
        como("PROFISSIONAL_NORTE", get("/api/painel/comparecimentos/pendentes/atrasados"))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void equipeVeOClienteDoPendente() throws Exception {
        como("RECEPCAO", get("/api/unidades/{u}/comparecimentos/pendentes/dia-anterior", centro.unidade().getId()))
                .andExpect(jsonPath("$.itens[0].clienteId").isNumber());
    }

    @ParameterizedTest(name = "{0} abre o painel do cliente: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 200", "OUTRO_CLIENTE, 200", "PROFISSIONAL, 403", "RECEPCAO, 403",
            "ADMIN, 403"})
    void painelDoCliente(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, get("/api/me/painel")));
    }

    @Test
    void cadaClienteSoContaOsProprios() throws Exception {
        como("DONO", get("/api/me/painel")).andExpect(jsonPath("$.resumo.pendentesRegistro").value(1));
        como("OUTRO_CLIENTE", get("/api/me/painel")).andExpect(jsonPath("$.resumo.pendentesRegistro").value(0))
                .andExpect(jsonPath("$.resumo.realizados").value(0));
    }
}
