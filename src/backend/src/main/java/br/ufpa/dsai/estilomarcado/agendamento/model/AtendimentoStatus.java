package br.ufpa.dsai.estilomarcado.agendamento.model;

/**
 * Situacao de um atendimento na agenda do profissional.
 *
 * <p>{@code AGENDADO} e {@code CONFIRMADO} sao reservas em aberto. Depois do
 * inicio, a equipe registra o resultado: {@code REALIZADO} (o cliente
 * compareceu) ou {@code NAO_COMPARECEU} (faltou). Enquanto o resultado nao e
 * registrado, um atendimento passado em aberto fica pendente de registro.</p>
 */
public enum AtendimentoStatus {
    AGENDADO,
    CONFIRMADO,
    CANCELADO,
    REALIZADO,
    NAO_COMPARECEU;

    /** Reserva ainda sem resultado: pode ser confirmada, cancelada ou registrada. */
    public boolean emAberto() {
        return this == AGENDADO || this == CONFIRMADO;
    }

    /** Resultado de comparecimento registrado pela equipe. */
    public boolean registrado() {
        return this == REALIZADO || this == NAO_COMPARECEU;
    }
}
