package br.ufpa.dsai.estilomarcado.fidelidade;

import static br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.CREDITO;
import static br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.DEBITO;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.agendamento.AgendamentoConflitoException;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos;

/** Credito, debito, saldo e lotes de uma carteira no banco real. */
class MovimentacaoDePontosTest extends CenarioDeCarteira {

    long joana;

    @BeforeEach
    void montar() {
        montarEstabelecimentos();
        joana = clienteAvulso("Joana");
    }

    @Test
    void primeiroLancamentoCriaACarteiraEGravaOSaldoDepois() {
        assertEquals(0, saldo(joana, centro));
        LancamentoDePontos credito = ajustar(joana, centro, CREDITO, 30);
        LancamentoDePontos debito = ajustar(joana, centro, DEBITO, 12);
        assertEquals(30, credito.getSaldoApos());
        assertEquals(18, debito.getSaldoApos());
        assertEquals(-12, debito.getPontos());
        assertEquals(18, saldo(joana, centro));
        assertEquals(List.of(30L, -12L), pontosLancados(joana, centro));
        assertEquals(1, contar("select count(*) from carteira_pontos"));
    }

    @Test
    void carteirasDeEstabelecimentosDiferentesSaoSeparadas() {
        ajustar(joana, centro, CREDITO, 30);
        ajustar(joana, norte, CREDITO, 5);
        assertEquals(30, saldo(joana, centro));
        assertEquals(5, saldo(joana, norte));
        AgendamentoConflitoException erro = assertThrows(AgendamentoConflitoException.class,
                () -> ajustar(joana, norte, DEBITO, 6));
        assertEquals("SALDO_INSUFICIENTE", erro.getCodigo());
    }

    @Test
    void debitoMaiorQueOSaldoNaoGravaNada() {
        ajustar(joana, centro, CREDITO, 10);
        assertThrows(AgendamentoConflitoException.class, () -> ajustar(joana, centro, DEBITO, 11));
        assertEquals(10, saldo(joana, centro));
        assertEquals(List.of(10L), pontosLancados(joana, centro));
        assertEquals(List.of(10L), restantes(joana, centro));
        ajustar(joana, centro, DEBITO, 10);
        assertEquals(0, saldo(joana, centro));
    }

    @Test
    void debitoSemCarteiraERecusado() {
        assertThrows(AgendamentoConflitoException.class, () -> ajustar(joana, centro, DEBITO, 1));
        assertEquals(0, contar("select count(*) from lancamento_pontos"));
    }

    @Test
    void creditoSemValidadeAbreLoteQueNaoVence() {
        LancamentoDePontos credito = ajustar(joana, centro, CREDITO, 30);
        assertNull(vencimentoDoLote(credito.getId()));
        assertEquals(List.of(30L), restantes(joana, centro));
    }

    @Test
    void creditoAbreLoteComAValidadeDoEstabelecimento() {
        validade(centro, 90);
        LancamentoDePontos credito = ajustar(joana, centro, CREDITO, 30);
        assertEquals(AGORA.plus(Duration.ofDays(90)), vencimentoDoLote(credito.getId()));
    }

    @Test
    void mudarAValidadeNaoMudaOVencimentoDosLotesAntigos() {
        validade(centro, 90);
        LancamentoDePontos antigo = ajustar(joana, centro, CREDITO, 30);
        validade(centro, 10);
        LancamentoDePontos novo = ajustar(joana, centro, CREDITO, 5);
        assertEquals(AGORA.plus(Duration.ofDays(90)), vencimentoDoLote(antigo.getId()));
        assertEquals(AGORA.plus(Duration.ofDays(10)), vencimentoDoLote(novo.getId()));
    }

    @Test
    void debitoConsomePrimeiroOLoteQueVenceAntes() {
        validade(centro, 90);
        ajustar(joana, centro, CREDITO, 30);
        validade(centro, 10);
        ajustar(joana, centro, CREDITO, 20);
        ajustar(joana, centro, DEBITO, 25);
        assertEquals(List.of(25L, 0L), restantes(joana, centro));
        assertLotesBatemComOSaldo(joana, centro);
    }

    @Test
    void lotesQueNaoVencemSaoConsumidosPorUltimo() {
        ajustar(joana, centro, CREDITO, 30);
        validade(centro, 60);
        ajustar(joana, centro, CREDITO, 20);
        ajustar(joana, centro, DEBITO, 25);
        assertEquals(List.of(25L, 0L), restantes(joana, centro));
    }

    @Test
    void noEmpateDeVencimentoOLoteMaisAntigoSaiPrimeiro() {
        validade(centro, 30);
        ajustar(joana, centro, CREDITO, 10);
        ajustar(joana, centro, CREDITO, 10);
        ajustar(joana, centro, DEBITO, 15);
        assertEquals(List.of(0L, 5L), restantes(joana, centro));
        assertLotesBatemComOSaldo(joana, centro);
    }

    @Test
    void ajusteGuardaAutorEMotivo() {
        ajustar(joana, centro, CREDITO, 7);
        assertEquals(centro.admin().getId(), jdbc.queryForObject("select autor_id from lancamento_pontos",
                Long.class));
        assertEquals("ajuste de teste", jdbc.queryForObject("select motivo from lancamento_pontos", String.class));
        assertEquals("AJUSTE", jdbc.queryForObject("select origem from lancamento_pontos", String.class));
    }
}
