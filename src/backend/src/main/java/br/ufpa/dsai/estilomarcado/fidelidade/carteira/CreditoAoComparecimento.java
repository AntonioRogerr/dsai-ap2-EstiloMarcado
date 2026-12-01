package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import br.ufpa.dsai.estilomarcado.agendamento.ComparecimentoRegistrado;

/**
 * Credita ou estorna os pontos depois do commit do registro ou da correcao
 * do comparecimento. Uma falha aqui nunca desfaz o registro: o atendimento
 * fica fora de sincronia e o reprocessamento o acerta depois.
 */
@Component
public class CreditoAoComparecimento {

    private static final Logger LOG = LoggerFactory.getLogger(CreditoAoComparecimento.class);

    private final PontosDosAtendimentos pontos;

    public CreditoAoComparecimento(PontosDosAtendimentos pontos) {
        this.pontos = pontos;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoRegistrar(ComparecimentoRegistrado evento) {
        try {
            pontos.sincronizar(evento.dados().atendimentoId(), evento.eventoId());
        } catch (RuntimeException erro) {
            LOG.warn("pontos do atendimento {} ficam para o reprocessamento (evento {})",
                    evento.dados().atendimentoId(), evento.eventoId(), erro);
        }
    }
}
