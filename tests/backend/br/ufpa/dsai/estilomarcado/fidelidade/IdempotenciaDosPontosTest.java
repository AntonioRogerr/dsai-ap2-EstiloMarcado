package br.ufpa.dsai.estilomarcado.fidelidade;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;

import br.ufpa.dsai.estilomarcado.agendamento.ComparecimentoRegistrado;
import br.ufpa.dsai.estilomarcado.agendamento.model.AtendimentoStatus;
import br.ufpa.dsai.estilomarcado.agendamento.repository.AtendimentoRepository;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.PontosDosAtendimentos;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.PontosDosAtendimentos.Resultado;

/**
 * O mesmo atendimento nunca credita duas vezes: evento repetido, evento
 * antigo entregue depois da correcao e sincronizacoes simultaneas chegam
 * sempre a um credito ativo no maximo.
 */
class IdempotenciaDosPontosTest extends CenarioDeCarteira {

    static final LocalDateTime INICIO = SEGUNDA.atTime(10, 0);

    @Autowired PontosDosAtendimentos pontos;
    @Autowired AtendimentoRepository atendimentos;
    @Autowired ApplicationEventPublisher publicador;

    long atendimento;
    long cliente;

    @BeforeEach
    void montar() throws Exception {
        montarEstabelecimentos();
        publicarRegraDoCentro();
        atendimento = reserva(cliente("Joana"), INICIO);
        cliente = clienteDo(atendimento);
        chegarEm(SEGUNDA.atTime(11, 0));
    }

    @Test
    void eventoRepetidoNaoCreditaDuasVezes() throws Exception {
        registrar(atendimento, "REALIZADO");
        ComparecimentoRegistrado evento = eventoAtual(AtendimentoStatus.AGENDADO);
        publicarDepoisDoCommit(evento);
        publicarDepoisDoCommit(evento);
        assertEquals(20, saldo(cliente, centro));
        assertEquals(List.of("CREDITO"), tiposLancados(cliente, centro));
    }

    @Test
    void eventoDeRealizadoEntregueDepoisDaCorrecaoNaoCreditaDeNovo() throws Exception {
        registrar(atendimento, "REALIZADO");
        ComparecimentoRegistrado antigo = eventoAtual(AtendimentoStatus.AGENDADO);
        corrigir(atendimento, "NAO_COMPARECEU");
        publicarDepoisDoCommit(antigo);
        assertEquals(0, saldo(cliente, centro));
        assertEquals(List.of("CREDITO", "ESTORNO"), tiposLancados(cliente, centro));
    }

    @Test
    void eventoDeFaltaRepetidoNaoEstornaDuasVezes() throws Exception {
        registrar(atendimento, "REALIZADO");
        corrigir(atendimento, "NAO_COMPARECEU");
        ComparecimentoRegistrado falta = eventoAtual(AtendimentoStatus.REALIZADO);
        publicarDepoisDoCommit(falta);
        assertEquals(List.of(20L, -20L), pontosLancados(cliente, centro));
    }

    @Test
    void sincronizarDeNovoNaoMudaNada() throws Exception {
        registrar(atendimento, "REALIZADO");
        assertEquals(Resultado.SEM_MUDANCA, pontos.sincronizar(atendimento, null));
        corrigir(atendimento, "NAO_COMPARECEU");
        assertEquals(Resultado.SEM_MUDANCA, pontos.sincronizar(atendimento, null));
        assertEquals(2, contar("select count(*) from lancamento_pontos"));
    }

    @Test
    void atendimentoInexistenteNaoMudaNada() {
        assertEquals(Resultado.SEM_MUDANCA, pontos.sincronizar(999_999L, null));
    }

    @Test
    void sincronizacoesSimultaneasCreditamUmaVez() throws Exception {
        marcarSemPassarPelaCarteira(atendimento, "REALIZADO");
        int vezes = 8;
        ExecutorService executor = Executors.newFixedThreadPool(vezes);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Resultado>> resultados = new ArrayList<>();
        try {
            for (int i = 0; i < vezes; i++) {
                Callable<Resultado> tarefa = () -> {
                    largada.await();
                    return pontos.sincronizar(atendimento, null);
                };
                resultados.add(executor.submit(tarefa));
            }
            largada.countDown();
            long creditados = 0;
            for (Future<Resultado> resultado : resultados) {
                if (resultado.get() == Resultado.CREDITADO) {
                    creditados++;
                }
            }
            assertEquals(1, creditados);
        } finally {
            executor.shutdownNow();
        }
        assertEquals(20, saldo(cliente, centro));
        assertEquals(1, contar("select count(*) from lancamento_pontos"));
    }

    /** O evento que o registro publicaria agora, com o ultimo id de agendamento_evento. */
    private ComparecimentoRegistrado eventoAtual(AtendimentoStatus anterior) {
        long eventoId = jdbc.queryForObject("""
                select max(id) from agendamento_evento where atendimento_id = ?""", Long.class, atendimento);
        return transacao.execute(status -> ComparecimentoRegistrado.de(eventoId,
                atendimentos.findById(atendimento).orElseThrow(), anterior));
    }

    private void publicarDepoisDoCommit(ComparecimentoRegistrado evento) {
        transacao.executeWithoutResult(status -> publicador.publishEvent(evento));
    }
}
