package br.ufpa.dsai.estilomarcado.relatorio;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Retorno depois da falta sobre a fixture de {@link CenarioDeRelatorio}. Em
 * outubro, a ultima falta de Joana (12/10) e a de Carlos (06/10) nao tem
 * retorno; so na segunda 05/10, Joana faltou com Bruno e voltou na terca.
 */
class RetornoDepoisDaFaltaApiTest extends CenarioDeRelatorio {

    @BeforeEach
    void montar() throws Exception {
        montarFixture();
    }

    @Test
    void naUltimaFaltaDoMesNinguemVoltou() throws Exception {
        como(centro.recepcao(), retorno("2026-10-01", "2026-10-31")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.total.clientes").value(2))
                .andExpect(jsonPath("$.total.voltaram").value(0))
                .andExpect(jsonPath("$.total.semRetorno").value(2))
                .andExpect(jsonPath("$.total.taxaRetorno").value(0.0))
                .andExpect(jsonPath("$.porProfissional.length()").value(2))
                .andExpect(jsonPath("$.porProfissional[0].nome").value("Ana Centro"))
                .andExpect(jsonPath("$.porProfissional[0].retorno.clientes").value(1))
                .andExpect(jsonPath("$.porProfissional[1].nome").value("Bruno Centro"));
    }

    @Test
    void quemFaltouNaSegundaEVoltouNaTercaConta() throws Exception {
        como(centro.admin(), retorno("2026-10-05", "2026-10-05")).andExpect(status().isOk())
                .andExpect(jsonPath("$.total.clientes").value(1))
                .andExpect(jsonPath("$.total.voltaram").value(1))
                .andExpect(jsonPath("$.total.taxaRetorno").value(1.0))
                .andExpect(jsonPath("$.porProfissional.length()").value(1))
                .andExpect(jsonPath("$.porProfissional[0].nome").value("Bruno Centro"));
    }

    @Test
    void novoAgendamentoContaComoReagendou() throws Exception {
        reserva(carlos, centro.corte(), centro.bruno(), CONSULTA.toLocalDate().plusDays(5).atTime(10, 0));
        como(centro.admin(), retorno("2026-10-06", "2026-10-06"))
                .andExpect(jsonPath("$.total.clientes").value(1))
                .andExpect(jsonPath("$.total.voltaram").value(0))
                .andExpect(jsonPath("$.total.reagendaram").value(1))
                .andExpect(jsonPath("$.total.semRetorno").value(0));
    }

    @Test
    void atendimentoEmOutraFilialNaoContaComoRetorno() throws Exception {
        como(norte.admin(), get("/api/unidades/{u}/relatorios/comparecimento/retorno", norte.unidade().getId())
                .param("de", "2026-10-01").param("ate", "2026-10-31"))
                .andExpect(jsonPath("$.total.clientes").value(1))
                .andExpect(jsonPath("$.total.voltaram").value(0));
    }

    @Test
    void filtroDeProfissionalEscolheAUltimaFaltaComEle() throws Exception {
        como(centro.admin(), retorno("2026-10-01", "2026-10-31")
                .param("profissionalId", centro.bruno().getId().toString()))
                .andExpect(jsonPath("$.total.clientes").value(2))
                .andExpect(jsonPath("$.total.voltaram").value(1))
                .andExpect(jsonPath("$.total.taxaRetorno").value(0.5));
    }

    @Test
    void semFaltasNoPeriodoTaxaNula() throws Exception {
        como(centro.admin(), retorno("2026-09-01", "2026-09-30"))
                .andExpect(jsonPath("$.total.clientes").value(0))
                .andExpect(jsonPath("$.total.taxaRetorno").doesNotExist())
                .andExpect(jsonPath("$.porProfissional.length()").value(0));
    }

    @Test
    void mesmasPermissoesDoRelatorio() throws Exception {
        como(centro.contaAna(), retorno("2026-10-01", "2026-10-31")).andExpect(status().isForbidden());
        como(joana, retorno("2026-10-01", "2026-10-31")).andExpect(status().isForbidden());
        como(norte.recepcao(), retorno("2026-10-01", "2026-10-31")).andExpect(status().isNotFound());
    }

    @Test
    void csvDoRetorno() throws Exception {
        byte[] arquivo = como(centro.admin(), get("/api/unidades/{u}/relatorios/comparecimento/exportacao",
                centro.unidade().getId()).param("visao", "RETORNO").param("de", "2026-10-05").param("ate", "2026-10-06"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        String[] linhas = new String(arquivo, 3, arquivo.length - 3, StandardCharsets.UTF_8).split("\r\n");
        assertEquals("Profissional;Clientes que faltaram;Voltaram;Reagendaram;Sem retorno;Retorno (%)", linhas[0]);
        assertEquals("Bruno Centro;2;1;0;1;50,0", linhas[1]);
        assertEquals("Total;2;1;0;1;50,0", linhas[2]);
    }

    private MockHttpServletRequestBuilder retorno(String de, String ate) {
        return get("/api/unidades/{u}/relatorios/comparecimento/retorno", centro.unidade().getId())
                .param("de", de).param("ate", ate);
    }
}
