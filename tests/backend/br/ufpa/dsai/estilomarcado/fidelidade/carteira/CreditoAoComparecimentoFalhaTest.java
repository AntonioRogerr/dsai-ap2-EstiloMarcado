package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.agendamento.ComparecimentoRegistrado;
import br.ufpa.dsai.estilomarcado.agendamento.model.AtendimentoStatus;

/** Uma falha na carteira nunca sobe para quem registrou o comparecimento. */
class CreditoAoComparecimentoFalhaTest {

    @Test
    void falhaNaSincronizacaoFicaParaOReprocessamento() {
        PontosDosAtendimentos pontos = mock(PontosDosAtendimentos.class);
        when(pontos.sincronizar(42L, 7L)).thenThrow(new IllegalStateException("banco fora"));
        CreditoAoComparecimento ouvinte = new CreditoAoComparecimento(pontos);

        assertDoesNotThrow(() -> ouvinte.aoRegistrar(realizado(42L, 7L)));
        verify(pontos).sincronizar(42L, 7L);
    }

    @Test
    void sincronizaOAtendimentoDoEventoComOIdDoEvento() {
        PontosDosAtendimentos pontos = mock(PontosDosAtendimentos.class);
        new CreditoAoComparecimento(pontos).aoRegistrar(realizado(10L, 3L));
        verify(pontos).sincronizar(10L, 3L);
    }

    private static ComparecimentoRegistrado realizado(Long atendimentoId, Long eventoId) {
        return new ComparecimentoRegistrado.AtendimentoRealizado(new ComparecimentoRegistrado.Dados(eventoId,
                atendimentoId, 1L, null, 1L, 1L, 1L, "Corte", null, null, "America/Sao_Paulo", null, 1L,
                AtendimentoStatus.AGENDADO));
    }
}
