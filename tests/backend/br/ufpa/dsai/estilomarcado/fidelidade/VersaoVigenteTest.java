package br.ufpa.dsai.estilomarcado.fidelidade;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Versao vigente num instante. Versao 1 desde 01/10 12:00Z, versao 2 desde
 * 01/11 03:00Z e versao 3, cancelada, que comecaria em 15/11.
 */
class VersaoVigenteTest extends CenarioDeFidelidade {

    @BeforeEach
    void montar() throws Exception {
        montarEstabelecimentos();
        publicar(centro.admin(), centro, "{\"pontosPorAtendimento\": 10}").andExpect(status().isCreated());
        publicar(centro.admin(), centro, "{\"vigenteDesde\": \"2026-11-01T03:00:00Z\", \"pontosPorAtendimento\": 20}")
                .andExpect(status().isCreated());
        publicar(centro.admin(), centro, "{\"vigenteDesde\": \"2026-11-15T03:00:00Z\", \"programaAtivo\": false}")
                .andExpect(status().isCreated());
        como(centro.admin(), delete(BASE + "/regras/3", estabelecimento(centro))).andExpect(status().isOk());
    }

    ResultActions vigente(String em) throws Exception {
        var consulta = get(BASE + "/regras/vigente", estabelecimento(centro));
        if (em != null) {
            consulta.param("em", em);
        }
        return como(centro.recepcao(), consulta);
    }

    @Test
    void semInstanteDevolveAVigenteAgora() throws Exception {
        vigente(null).andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value(1))
                .andExpect(jsonPath("$.situacao").value("VIGENTE"))
                .andExpect(jsonPath("$.vigenteAte").value("2026-11-01T03:00:00Z"));
    }

    @Test
    void instanteNoFuturoDevolveAVersaoProgramada() throws Exception {
        vigente("2026-11-01T03:00:00Z").andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value(2))
                .andExpect(jsonPath("$.situacao").value("PROGRAMADA"));
        vigente("2026-11-01T02:59:59Z").andExpect(jsonPath("$.numero").value(1));
    }

    @Test
    void versaoCanceladaNaoEDevolvidaEAAnteriorContinua() throws Exception {
        vigente("2026-11-20T12:00:00Z").andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value(2))
                .andExpect(jsonPath("$.vigenteAte").doesNotExist());
    }

    @Test
    void antesDaPrimeiraVersaoNaoHaVigente() throws Exception {
        vigente("2026-10-01T11:59:59Z").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensagem").value("nenhuma versao vigente em 2026-10-01T11:59:59Z"));
    }

    @Test
    void instanteComFusoEConvertido() throws Exception {
        vigente("2026-10-31T23:30:00-04:00").andExpect(jsonPath("$.numero").value(2));
        vigente("2026-10-31T23:30:00-03:00").andExpect(jsonPath("$.numero").value(1));
    }

    @Test
    void instanteInvalidoERecusado() throws Exception {
        vigente("ontem").andExpect(status().isBadRequest());
    }

    @Test
    void estabelecimentoSemVersoesNaoTemVigente() throws Exception {
        como(norte.recepcao(), get(BASE + "/regras/vigente", estabelecimento(norte)))
                .andExpect(status().isNotFound());
    }
}
