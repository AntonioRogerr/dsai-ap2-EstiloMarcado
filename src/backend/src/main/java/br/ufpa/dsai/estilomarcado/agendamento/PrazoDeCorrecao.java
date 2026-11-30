package br.ufpa.dsai.estilomarcado.agendamento;

import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import br.ufpa.dsai.estilomarcado.agendamento.model.Atendimento;

/**
 * Prazo para corrigir um comparecimento registrado, contado do ultimo
 * registro ({@code app.comparecimento.prazo-correcao}, padrao 48 horas).
 * Fica num so lugar para a regra da correcao e as telas que mostram ate
 * quando ela vale nunca divergirem.
 */
@Component
public class PrazoDeCorrecao {

    private final Duration prazo;

    public PrazoDeCorrecao(@Value("${app.comparecimento.prazo-correcao:PT48H}") Duration prazo) {
        if (prazo == null || prazo.isNegative() || prazo.isZero()) {
            throw new IllegalStateException("app.comparecimento.prazo-correcao deve ser positivo");
        }
        this.prazo = prazo;
    }

    /** Ultimo instante em que o registro ainda pode ser corrigido; nulo sem registro. */
    public Instant corrigivelAte(Atendimento atendimento) {
        Instant registradoEm = atendimento.getRegistradoEm();
        return registradoEm == null ? null : registradoEm.plus(prazo);
    }

    /** Verdadeiro quando o atendimento tem registro e o prazo de correcao ja passou. */
    public boolean encerrado(Atendimento atendimento, Instant agora) {
        Instant limite = corrigivelAte(atendimento);
        return limite != null && agora.isAfter(limite);
    }
}
