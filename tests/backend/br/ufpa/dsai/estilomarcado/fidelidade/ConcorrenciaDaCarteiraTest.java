package br.ufpa.dsai.estilomarcado.fidelidade;

import static br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.CREDITO;
import static br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.DEBITO;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.agendamento.AgendamentoConflitoException;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos;

/**
 * Movimentacoes simultaneas na mesma carteira: a trava da linha serializa
 * tudo, entao o saldo nao se perde, o debito nunca passa do saldo e cada
 * lancamento grava um saldo depois diferente.
 */
class ConcorrenciaDaCarteiraTest extends CenarioDeCarteira {

    static final int VEZES = 10;

    long joana;

    @BeforeEach
    void montar() {
        montarEstabelecimentos();
        joana = clienteAvulso("Joana");
    }

    @Test
    void creditosSimultaneosSomamTodos() throws Exception {
        List<LancamentoDePontos> creditos = aoMesmoTempo(() -> ajustar(joana, centro, CREDITO, 5));
        assertEquals(VEZES * 5, saldo(joana, centro));
        assertEquals(VEZES, creditos.size());
        assertEquals(VEZES, new HashSet<>(creditos.stream().map(LancamentoDePontos::getSaldoApos).toList()).size());
        assertEquals(1, contar("select count(*) from carteira_pontos"));
        assertLotesBatemComOSaldo(joana, centro);
    }

    @Test
    void debitosSimultaneosNuncaPassamDoSaldo() throws Exception {
        ajustar(joana, centro, CREDITO, 35);
        List<LancamentoDePontos> debitos = aoMesmoTempo(() -> ajustar(joana, centro, DEBITO, 10));
        assertEquals(3, debitos.size());
        assertEquals(5, saldo(joana, centro));
        assertEquals(4, contar("select count(*) from lancamento_pontos"));
        assertLotesBatemComOSaldo(joana, centro);
    }

    @Test
    void primeiraMovimentacaoSimultaneaCriaUmaCarteiraSo() throws Exception {
        long lia = clienteAvulso("Lia");
        aoMesmoTempo(() -> ajustar(lia, norte, CREDITO, 1));
        assertEquals(1, contar("select count(*) from carteira_pontos where cliente_id = ?", lia));
        assertEquals(VEZES, saldo(lia, norte));
    }

    @Test
    void saldoDepoisSegueAOrdemDosLancamentos() throws Exception {
        ajustar(joana, centro, CREDITO, 100);
        aoMesmoTempo(() -> ajustar(joana, centro, DEBITO, 3));
        List<Long> pontos = pontosLancados(joana, centro);
        List<Long> saldos = jdbc.queryForList("select saldo_apos from lancamento_pontos order by id", Long.class);
        long acumulado = 0;
        for (int i = 0; i < pontos.size(); i++) {
            acumulado += pontos.get(i);
            assertEquals(acumulado, saldos.get(i));
        }
        assertEquals(acumulado, saldo(joana, centro));
    }

    /**
     * Dispara a acao {@value #VEZES} vezes ao mesmo tempo e devolve os
     * lancamentos das que deram certo; saldo insuficiente conta como recusa.
     */
    private List<LancamentoDePontos> aoMesmoTempo(Supplier<LancamentoDePontos> acao) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(VEZES);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<LancamentoDePontos>> futuros = new ArrayList<>();
        try {
            for (int i = 0; i < VEZES; i++) {
                futuros.add(executor.submit(() -> {
                    largada.await();
                    return acao.get();
                }));
            }
            largada.countDown();
            List<LancamentoDePontos> feitos = new ArrayList<>();
            for (Future<LancamentoDePontos> futuro : futuros) {
                try {
                    LancamentoDePontos lancamento = futuro.get();
                    if (lancamento != null) {
                        feitos.add(lancamento);
                    }
                } catch (ExecutionException erro) {
                    if (!(erro.getCause() instanceof AgendamentoConflitoException)) {
                        throw erro;
                    }
                }
            }
            return feitos;
        } finally {
            executor.shutdownNow();
        }
    }
}
