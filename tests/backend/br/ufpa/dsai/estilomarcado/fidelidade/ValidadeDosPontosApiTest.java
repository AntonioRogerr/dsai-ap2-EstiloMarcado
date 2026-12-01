package br.ufpa.dsai.estilomarcado.fidelidade;

import static br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.CREDITO;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos;

/** Consulta e alteracao da validade dos pontos pela API. */
class ValidadeDosPontosApiTest extends CenarioDeCarteira {

    static final String VALIDADE = BASE + "/validade";

    @BeforeEach
    void montar() {
        montarEstabelecimentos();
    }

    @Test
    void semConfiguracaoOsPontosNaoVencem() throws Exception {
        como(centro.recepcao(), get(VALIDADE, estabelecimento(centro))).andExpect(status().isOk())
                .andExpect(jsonPath("$.dias").doesNotExist())
                .andExpect(jsonPath("$.atualizadaEm").doesNotExist());
    }

    @Test
    void gestorAlteraEAEquipeVe() throws Exception {
        alterar(centro.admin(), centro, "{\"dias\": 180}").andExpect(status().isOk())
                .andExpect(jsonPath("$.dias").value(180))
                .andExpect(jsonPath("$.atualizadaEm").value(AGORA.toString()))
                .andExpect(jsonPath("$.atualizadaPor").value(centro.admin().getNome()));
        como(recepcaoDoCentroSul, get(VALIDADE, estabelecimento(centro)))
                .andExpect(jsonPath("$.dias").value(180));
        alterar(centro.admin(), centro, "{\"dias\": null}").andExpect(status().isOk())
                .andExpect(jsonPath("$.dias").doesNotExist());
        assertEquals(1, contar("select count(*) from validade_pontos where dias is null"));
    }

    @Test
    void validadeVaiDeUmDiaACincoAnos() throws Exception {
        alterar(centro.admin(), centro, "{\"dias\": 0}").andExpect(status().isBadRequest());
        alterar(centro.admin(), centro, "{\"dias\": 1826}").andExpect(status().isBadRequest());
        alterar(centro.admin(), centro, "{\"dias\": -3}").andExpect(status().isBadRequest());
        alterar(centro.admin(), centro, "{\"dias\": 1}").andExpect(status().isOk());
        alterar(centro.admin(), centro, "{\"dias\": 1825}").andExpect(status().isOk());
    }

    @Test
    void novaValidadeValeParaOsCreditosSeguintes() throws Exception {
        long joana = clienteAvulso("Joana");
        LancamentoDePontos antes = ajustar(joana, centro, CREDITO, 10);
        alterar(centro.admin(), centro, "{\"dias\": 45}").andExpect(status().isOk());
        LancamentoDePontos depois = ajustar(joana, centro, CREDITO, 10);
        assertNull(vencimentoDoLote(antes.getId()));
        assertEquals(AGORA.plus(Duration.ofDays(45)), vencimentoDoLote(depois.getId()));
    }

    @Test
    void soOGestorAltera() throws Exception {
        alterar(centro.recepcao(), centro, "{\"dias\": 30}").andExpect(status().isForbidden());
        alterar(adminDoCentroSul, centro, "{\"dias\": 30}").andExpect(status().isForbidden());
        alterar(centro.contaAna(), centro, "{\"dias\": 30}").andExpect(status().isForbidden());
        alterar(cliente("Joana"), centro, "{\"dias\": 30}").andExpect(status().isForbidden());
        assertEquals(0, contar("select count(*) from validade_pontos"));
    }

    @Test
    void outroEstabelecimentoE404() throws Exception {
        alterar(norte.admin(), centro, "{\"dias\": 30}").andExpect(status().isNotFound());
        como(norte.recepcao(), get(VALIDADE, estabelecimento(centro))).andExpect(status().isNotFound());
    }

    @Test
    void profissionalEClienteNaoConsultam() throws Exception {
        como(centro.contaAna(), get(VALIDADE, estabelecimento(centro))).andExpect(status().isForbidden());
        como(cliente("Joana"), get(VALIDADE, estabelecimento(centro))).andExpect(status().isForbidden());
    }

    private ResultActions alterar(Usuario quem, Equipe equipe, String json) throws Exception {
        return como(quem, put(VALIDADE, estabelecimento(equipe)), json);
    }
}
