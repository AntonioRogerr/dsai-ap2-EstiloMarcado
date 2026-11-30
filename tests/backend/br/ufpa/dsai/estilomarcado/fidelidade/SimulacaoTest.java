package br.ufpa.dsai.estilomarcado.fidelidade;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Simulacao no Centro. Versao 1 desde agora (01/10): 10 por atendimento e 15
 * de bonus no Degrade. Versao 2 desde 01/11: 1 ponto a cada R$ 10.
 */
class SimulacaoTest extends CenarioDeFidelidade {

    long corte;
    long degrade;

    @BeforeEach
    void montar() throws Exception {
        montarEstabelecimentos();
        corte = centro.corte().getId();
        degrade = variacao(corte, "Degrade");
        publicar(centro.admin(), centro, """
                {"pontosPorAtendimento": 10, "bonus": [{"servicoId": %d, "variacaoId": %d, "pontos": 15}]}"""
                .formatted(corte, degrade)).andExpect(status().isCreated());
        publicar(centro.admin(), centro, """
                {"vigenteDesde": "2026-11-01T03:00:00Z", "pontosPorFaixa": 1, "valorDaFaixa": 10}""")
                .andExpect(status().isCreated());
    }

    ResultActions simular(Usuario quem, String json) throws Exception {
        return como(quem, post(BASE + "/simulacao", estabelecimento(centro)), json);
    }

    @Test
    void semInstanteUsaAVersaoDeAgora() throws Exception {
        simular(centro.recepcao(), "{\"servicoId\": %d, \"preco\": 80}".formatted(corte))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.proposta").value(false))
                .andExpect(jsonPath("$.versao").value(1))
                .andExpect(jsonPath("$.instante").value("2026-10-01T12:00:00Z"))
                .andExpect(jsonPath("$.motivo").value("PONTUADO"))
                .andExpect(jsonPath("$.total").value(10));
    }

    @Test
    void variacaoComBonusRecebeOBonus() throws Exception {
        simular(centro.admin(), "{\"servicoId\": %d, \"variacaoId\": %d, \"preco\": 80}".formatted(corte, degrade))
                .andExpect(jsonPath("$.total").value(25))
                .andExpect(jsonPath("$.linhas[1].tipo").value("BONUS_VARIACAO"));
    }

    @Test
    void instanteFuturoUsaAVersaoProgramada() throws Exception {
        simular(centro.admin(), """
                {"servicoId": %d, "variacaoId": %d, "preco": 85.50, "instante": "2026-11-10T15:00:00Z"}"""
                .formatted(corte, degrade))
                .andExpect(jsonPath("$.versao").value(2))
                .andExpect(jsonPath("$.total").value(8))
                .andExpect(jsonPath("$.linhas.length()").value(1));
    }

    @Test
    void antesDaPrimeiraVersaoNaoHaRegra() throws Exception {
        simular(centro.admin(), "{\"servicoId\": %d, \"preco\": 80, \"instante\": \"2026-09-01T12:00:00Z\"}"
                .formatted(corte))
                .andExpect(jsonPath("$.versao").doesNotExist())
                .andExpect(jsonPath("$.motivo").value("SEM_REGRA"));
    }

    @Test
    void propostaECalculadaSemSerPublicada() throws Exception {
        simular(centro.admin(), """
                {"servicoId": %d, "preco": 120, "proposta": {"pontosPorAtendimento": 5, "pontosPorFaixa": 2,
                 "valorDaFaixa": 50, "limitePorAtendimento": 8, "bonus": [{"servicoId": %d, "pontos": 3}]}}"""
                .formatted(corte, corte))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.proposta").value(true))
                .andExpect(jsonPath("$.versao").doesNotExist())
                .andExpect(jsonPath("$.bruto").value(12))
                .andExpect(jsonPath("$.total").value(8))
                .andExpect(jsonPath("$.tetoAplicado").value(true));
        assertEquals(2, contar("select count(*) from regra_fidelidade_versao"));
    }

    @Test
    void propostaDePausaNaoPontua() throws Exception {
        simular(centro.admin(), "{\"servicoId\": %d, \"preco\": 80, \"proposta\": {\"programaAtivo\": false}}"
                .formatted(corte))
                .andExpect(jsonPath("$.motivo").value("PROGRAMA_PAUSADO"));
    }

    @Test
    void propostaInvalidaOuComBonusDeOutroEstabelecimentoERecusada() throws Exception {
        simular(centro.admin(), "{\"servicoId\": %d, \"preco\": 80, \"proposta\": {\"pontosPorFaixa\": 1}}"
                .formatted(corte)).andExpect(status().isBadRequest());
        simular(centro.admin(), """
                {"servicoId": %d, "preco": 80, "proposta": {"bonus": [{"servicoId": %d, "pontos": 3}]}}"""
                .formatted(corte, norte.corte().getId())).andExpect(status().isBadRequest());
    }

    @Test
    void servicoEVariacaoPrecisamSerDoEstabelecimento() throws Exception {
        simular(centro.admin(), "{\"preco\": 80}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("servicoId obrigatorio"));
        simular(centro.admin(), "{\"servicoId\": %d, \"preco\": 80}".formatted(norte.corte().getId()))
                .andExpect(status().isBadRequest());
        long outra = variacao(norte.corte().getId(), "Social");
        simular(centro.admin(), "{\"servicoId\": %d, \"variacaoId\": %d, \"preco\": 80}".formatted(corte, outra))
                .andExpect(status().isBadRequest());
    }

    @Test
    void precoObrigatorioNaoNegativoEComDuasCasas() throws Exception {
        for (String preco : new String[] {"null", "-1", "10.001", "10000000000"}) {
            simular(centro.admin(), "{\"servicoId\": %d, \"preco\": %s}".formatted(corte, preco))
                    .andExpect(status().isBadRequest());
        }
        simular(centro.admin(), "{\"servicoId\": %d, \"preco\": 0}".formatted(corte))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(10));
    }

    @Test
    void soAEquipeDoEstabelecimentoSimula() throws Exception {
        String pedido = "{\"servicoId\": %d, \"preco\": 80}".formatted(corte);
        simular(recepcaoDoCentroSul, pedido).andExpect(status().isOk());
        simular(centro.contaAna(), pedido).andExpect(status().isForbidden());
        simular(cliente("Joana"), pedido).andExpect(status().isForbidden());
        simular(norte.admin(), pedido).andExpect(status().isNotFound());
    }
}
