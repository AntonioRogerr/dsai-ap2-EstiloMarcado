package br.ufpa.dsai.estilomarcado.fidelidade;

import static br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.CREDITO;
import static br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.DEBITO;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import br.ufpa.dsai.estilomarcado.agendamento.AgendamentoConflitoException;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.ExpiracaoDePontos;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos;

/**
 * Casos de borda que misturam estorno, saldo negativo, lotes e expiracao. A
 * Joana tem o Corte de segunda, 05/10, as 10:00 (20 pontos da regra do
 * Centro), ainda sem registro de comparecimento.
 */
class BordasDaCarteiraTest extends CenarioDeCarteira {

    @Autowired ExpiracaoDePontos expiracao;

    long atendimento;
    long joana;

    @BeforeEach
    void montar() throws Exception {
        montarEstabelecimentos();
        publicarRegraDoCentro();
        atendimento = reserva(cliente("Joana"), SEGUNDA.atTime(10, 0));
        joana = clienteDo(atendimento);
        chegarEm(SEGUNDA.atTime(11, 0));
    }

    @Test
    void estornoTiraDoProprioLoteDepoisDosOutrosEOResto() throws Exception {
        registrar(atendimento, "REALIZADO");
        ajustar(joana, centro, CREDITO, 10);
        ajustar(joana, centro, DEBITO, 15);
        assertEquals(List.of(5L, 10L), restantes(joana, centro));
        corrigir(atendimento, "NAO_COMPARECEU");
        assertEquals(List.of(0L, 0L), restantes(joana, centro));
        assertEquals(-5, saldo(joana, centro));
        assertLotesBatemComOSaldo(joana, centro);
    }

    @Test
    void ajusteDeCreditoCobreOSaldoNegativoEAbreLoteSoComOQueSobra() throws Exception {
        saldoNegativoDe15();
        LancamentoDePontos credito = ajustar(joana, centro, CREDITO, 20);
        assertEquals(5, credito.getSaldoApos());
        assertEquals(5, contar("select pontos from lote_pontos where credito_id = ?", credito.getId()));
        assertLotesBatemComOSaldo(joana, centro);
    }

    @Test
    void creditoMenorQueODeficitNaoAbreLote() throws Exception {
        saldoNegativoDe15();
        LancamentoDePontos credito = ajustar(joana, centro, CREDITO, 15);
        assertEquals(0, credito.getSaldoApos());
        assertEquals(0, contar("select count(*) from lote_pontos where credito_id = ?", credito.getId()));
        LancamentoDePontos parcial = ajustar(joana, centro, CREDITO, 3);
        assertEquals(3, contar("select pontos from lote_pontos where credito_id = ?", parcial.getId()));
    }

    @Test
    void debitoComSaldoNegativoERecusado() throws Exception {
        saldoNegativoDe15();
        AgendamentoConflitoException erro = assertThrows(AgendamentoConflitoException.class,
                () -> ajustar(joana, centro, DEBITO, 1));
        assertEquals("SALDO_INSUFICIENTE", erro.getCodigo());
        assertEquals(-15, saldo(joana, centro));
    }

    @Test
    void loteEstornadoNaoExpiraDepois() throws Exception {
        validade(centro, 1);
        registrar(atendimento, "REALIZADO");
        corrigir(atendimento, "NAO_COMPARECEU");
        RELOGIO.irPara(RELOGIO.instant().plus(Duration.ofDays(2)));
        assertEquals(0, expiracao.expirar());
        assertEquals(List.of("CREDITO", "ESTORNO"), tiposLancados(joana, centro));
    }

    @Test
    void expiracaoDepoisDeGastoParcialLevaSoORestoEOSaldoZera() throws Exception {
        validade(centro, 1);
        registrar(atendimento, "REALIZADO");
        ajustar(joana, centro, DEBITO, 7);
        RELOGIO.irPara(RELOGIO.instant().plus(Duration.ofDays(1)));
        assertEquals(1, expiracao.expirar());
        assertEquals(List.of(20L, -7L, -13L), pontosLancados(joana, centro));
        assertEquals(0, saldo(joana, centro));
    }

    @Test
    void expiracaoApareceNoExtratoDaEquipeComOSaldoDepois() throws Exception {
        validade(centro, 1);
        registrar(atendimento, "REALIZADO");
        RELOGIO.irPara(RELOGIO.instant().plus(Duration.ofDays(1)));
        expiracao.expirar();
        como(centro.recepcao(), get(BASE + "/carteiras/{cliente}/extrato", estabelecimento(centro), joana))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].tipo").value("EXPIRACAO"))
                .andExpect(jsonPath("$.itens[0].origem").value("VALIDADE"))
                .andExpect(jsonPath("$.itens[0].pontos").value(-20))
                .andExpect(jsonPath("$.itens[0].saldoApos").value(0))
                .andExpect(jsonPath("$.itens[0].atendimento").doesNotExist())
                .andExpect(jsonPath("$.itens[1].venceEm").exists());
    }

    @Test
    void validadeDesligadaTiraOsCreditosNovosDaListaDeVencimentos() throws Exception {
        validade(centro, 10);
        registrar(atendimento, "REALIZADO");
        validade(centro, null);
        ajustar(joana, centro, CREDITO, 50);
        como(centro.admin(), get(BASE + "/vencimentos", estabelecimento(centro)))
                .andExpect(jsonPath("$.itens[0].pontos").value(20))
                .andExpect(jsonPath("$.itens[0].saldo").value(70))
                .andExpect(jsonPath("$.pontos").value(20));
    }

    @Test
    void painelSeparaOsLancamentosNaViradaDoDiaLocal() throws Exception {
        RELOGIO.irPara(Instant.parse("2026-10-06T02:59:59Z"));
        ajustar(joana, centro, CREDITO, 4);
        RELOGIO.irPara(Instant.parse("2026-10-06T03:00:00Z"));
        ajustar(joana, centro, CREDITO, 6);
        como(centro.admin(), get(BASE + "/painel", estabelecimento(centro))
                        .param("de", SEGUNDA.toString()).param("ate", SEGUNDA.plusDays(1).toString()))
                .andExpect(jsonPath("$.porDia[0].movimento.creditadosPorAjuste").value(4))
                .andExpect(jsonPath("$.porDia[1].movimento.creditadosPorAjuste").value(6));
    }

    @Test
    void csvDoPeriodoTrazOsClientesNaOrdemDosLancamentos() throws Exception {
        long lia = clienteAvulso("Lia");
        ajustar(lia, centro, CREDITO, 2);
        registrar(atendimento, "REALIZADO");
        ajustar(lia, centro, DEBITO, 1);
        String csv = como(centro.admin(), get(BASE + "/lancamentos.csv", estabelecimento(centro))
                        .param("de", SEGUNDA.toString()).param("ate", SEGUNDA.toString()))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        String[] linhas = csv.split("\r\n");
        assertEquals(4, linhas.length);
        assertTrue(linhas[1].contains(";Lia;Crédito;"));
        assertTrue(linhas[2].contains(";Joana;Crédito;"));
        assertTrue(linhas[3].contains(";Lia;Débito;"));
    }

    @Test
    void pontosDoAtendimentoContinuamEstornadosDepoisDeGastos() throws Exception {
        saldoNegativoDe15();
        como(centro.recepcao(), get("/api/agendamentos/{id}/pontos", atendimento))
                .andExpect(jsonPath("$.situacao").value("ESTORNADO"))
                .andExpect(jsonPath("$.creditado").value(0));
    }

    /** Credita os 20 do atendimento, gasta 15 e corrige para falta: saldo -15. */
    private void saldoNegativoDe15() throws Exception {
        registrar(atendimento, "REALIZADO");
        ajustar(joana, centro, DEBITO, 15);
        corrigir(atendimento, "NAO_COMPARECEU");
        assertEquals(-15, saldo(joana, centro));
    }
}
