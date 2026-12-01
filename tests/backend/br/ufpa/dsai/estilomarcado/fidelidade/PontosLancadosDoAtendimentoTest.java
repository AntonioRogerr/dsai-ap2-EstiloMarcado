package br.ufpa.dsai.estilomarcado.fidelidade;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Pontos previstos e lancados do Corte da Joana de segunda, 05/10, as 10:00,
 * que vale 20 pontos pela regra do Centro.
 */
class PontosLancadosDoAtendimentoTest extends CenarioDeCarteira {

    Usuario joana;
    long atendimento;

    @BeforeEach
    void montar() throws Exception {
        montarEstabelecimentos();
        publicarRegraDoCentro();
        joana = cliente("Joana");
        atendimento = reserva(joana, SEGUNDA.atTime(10, 0));
        chegarEm(SEGUNDA.atTime(11, 0));
    }

    @Test
    void agendadoAindaNaoTemCredito() throws Exception {
        pontos(joana).andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("SEM_CREDITO"))
                .andExpect(jsonPath("$.creditado").value(0))
                .andExpect(jsonPath("$.previstos.motivo").value("NAO_REALIZADO"))
                .andExpect(jsonPath("$.lancamentos.length()").value(0));
    }

    @Test
    void realizadoMostraOCreditoAoLadoDoCalculo() throws Exception {
        registrar(atendimento, "REALIZADO");
        pontos(centro.recepcao())
                .andExpect(jsonPath("$.situacao").value("CREDITADO"))
                .andExpect(jsonPath("$.creditado").value(20))
                .andExpect(jsonPath("$.previstos.total").value(20))
                .andExpect(jsonPath("$.lancamentos.length()").value(1))
                .andExpect(jsonPath("$.lancamentos[0].tipo").value("CREDITO"))
                .andExpect(jsonPath("$.lancamentos[0].pontos").value(20))
                .andExpect(jsonPath("$.lancamentos[0].versao").value(1));
    }

    @Test
    void correcaoParaFaltaMostraOEstorno() throws Exception {
        registrar(atendimento, "REALIZADO");
        corrigir(atendimento, "NAO_COMPARECEU");
        pontos(joana)
                .andExpect(jsonPath("$.situacao").value("ESTORNADO"))
                .andExpect(jsonPath("$.creditado").value(0))
                .andExpect(jsonPath("$.lancamentos[1].tipo").value("ESTORNO"))
                .andExpect(jsonPath("$.lancamentos[1].pontos").value(-20));
    }

    @Test
    void creditadoDeNovoDepoisDoEstorno() throws Exception {
        registrar(atendimento, "REALIZADO");
        corrigir(atendimento, "NAO_COMPARECEU");
        corrigir(atendimento, "REALIZADO");
        pontos(centro.admin())
                .andExpect(jsonPath("$.situacao").value("CREDITADO"))
                .andExpect(jsonPath("$.creditado").value(20))
                .andExpect(jsonPath("$.lancamentos.length()").value(3));
    }

    @Test
    void realizadoSemCreditoAguardaOReprocessamento() throws Exception {
        marcarSemPassarPelaCarteira(atendimento, "REALIZADO");
        pontos(centro.recepcao())
                .andExpect(jsonPath("$.situacao").value("AGUARDANDO"))
                .andExpect(jsonPath("$.previstos.total").value(20))
                .andExpect(jsonPath("$.creditado").value(0));
    }

    @Test
    void realizadoQueNaoPontuaNaoAguardaNada() throws Exception {
        jdbc.update("update regra_fidelidade_versao set cancelada_em = now(), cancelada_por = ?",
                centro.admin().getId());
        registrar(atendimento, "REALIZADO");
        pontos(centro.recepcao())
                .andExpect(jsonPath("$.situacao").value("SEM_CREDITO"))
                .andExpect(jsonPath("$.previstos.motivo").value("SEM_REGRA"));
    }

    @Test
    void soQuemVeOAtendimentoVeOsPontos() throws Exception {
        pontos(cliente("Lia")).andExpect(status().isNotFound());
        pontos(norte.recepcao()).andExpect(status().isNotFound());
        como(joana, get("/api/agendamentos/{id}/pontos", 999_999)).andExpect(status().isNotFound());
    }

    private ResultActions pontos(Usuario quem) throws Exception {
        return como(quem, get("/api/agendamentos/{id}/pontos", atendimento));
    }
}
