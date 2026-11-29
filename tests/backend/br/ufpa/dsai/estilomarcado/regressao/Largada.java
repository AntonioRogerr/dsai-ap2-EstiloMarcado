package br.ufpa.dsai.estilomarcado.regressao;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Solta varias tarefas ao mesmo tempo, cada uma na propria thread, e junta os resultados. */
public final class Largada {

    @FunctionalInterface
    public interface Tarefa<T> {
        T executar(int indice) throws Exception;
    }

    private Largada() {
    }

    /** Devolve os resultados na ordem dos indices de 0 a {@code quantidade - 1}. */
    public static <T> List<T> disputar(int quantidade, Tarefa<T> tarefa) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(quantidade);
        try {
            CountDownLatch sinal = new CountDownLatch(1);
            List<Future<T>> futuros = new ArrayList<>();
            for (int i = 0; i < quantidade; i++) {
                int indice = i;
                futuros.add(executor.submit(() -> {
                    sinal.await();
                    return tarefa.executar(indice);
                }));
            }
            sinal.countDown();
            List<T> resultados = new ArrayList<>();
            for (Future<T> futuro : futuros) {
                resultados.add(futuro.get(60, TimeUnit.SECONDS));
            }
            return resultados;
        } finally {
            executor.shutdownNow();
        }
    }
}
