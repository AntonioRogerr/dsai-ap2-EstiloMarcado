package br.ufpa.dsai.estilomarcado.fidelidade;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import br.ufpa.dsai.estilomarcado.fidelidade.carteira.ReprocessamentoDePontos;

/**
 * O reprocessamento acerta os atendimentos que ficaram fora de sincronia com
 * a carteira nos ultimos 7 dias, sem nunca creditar duas vezes.
 */
class ReprocessamentoDePontosTest extends CenarioDeCarteira {

    @Autowired ReprocessamentoDePontos reprocessamento;

    long atendimento;
    long cliente;

    @BeforeEach
    void montar() throws Exception {
        montarEstabelecimentos();
        publicarRegraDoCentro();
        atendimento = reserva(cliente("Joana"), SEGUNDA.atTime(10, 0));
        cliente = clienteDo(atendimento);
        chegarEm(SEGUNDA.atTime(11, 0));
    }

    @Test
    void reprocessamentoCreditaRealizadoQueFicouSemCredito() {
        marcarSemPassarPelaCarteira(atendimento, "REALIZADO");
        assertEquals(1, reprocessamento.reprocessar());
        assertEquals(20, saldo(cliente, centro));
        assertNull(jdbc.queryForObject("select evento_id from lancamento_pontos", Long.class));
        assertEquals(0, reprocessamento.reprocessar());
        assertEquals(1, contar("select count(*) from lancamento_pontos"));
    }

    @Test
    void reprocessamentoEstornaFaltaComCreditoAtivo() throws Exception {
        registrar(atendimento, "REALIZADO");
        jdbc.update("update atendimento set status = 'NAO_COMPARECEU' where id = ?", atendimento);
        assertEquals(1, reprocessamento.reprocessar());
        assertEquals(List.of("CREDITO", "ESTORNO"), tiposLancados(cliente, centro));
        assertEquals(0, reprocessamento.reprocessar());
    }

    @Test
    void reprocessamentoIgnoraRegistrosDeMaisDeSeteDias() {
        marcarSemPassarPelaCarteira(atendimento, "REALIZADO");
        RELOGIO.irPara(RELOGIO.instant().plus(Duration.ofDays(7)).plusSeconds(1));
        assertEquals(0, reprocessamento.reprocessar());
        assertEquals(0, contar("select count(*) from lancamento_pontos"));
    }

    @Test
    void reprocessamentoIgnoraEstabelecimentoSemRegra() throws Exception {
        jdbc.update("update regra_fidelidade_versao set cancelada_em = now(), cancelada_por = ?",
                centro.admin().getId());
        marcarSemPassarPelaCarteira(atendimento, "REALIZADO");
        assertEquals(0, reprocessamento.reprocessar());
    }

    @Test
    void reprocessamentoDeRealizadoQueNaoPontuaNaoGravaNada() throws Exception {
        chegarEm(SEGUNDA.atTime(9, 0));
        publicar(centro.admin(), centro, "{\"programaAtivo\": false}").andExpect(
                org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isCreated());
        long depoisDaPausa = reserva(cliente("Lia"), SEGUNDA.atTime(10, 30));
        chegarEm(SEGUNDA.atTime(11, 0));
        marcarSemPassarPelaCarteira(depoisDaPausa, "REALIZADO");
        assertEquals(0, reprocessamento.reprocessar());
        assertEquals(0, contar("select count(*) from lancamento_pontos"));
    }
}
