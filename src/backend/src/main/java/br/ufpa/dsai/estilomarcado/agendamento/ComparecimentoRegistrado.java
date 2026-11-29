package br.ufpa.dsai.estilomarcado.agendamento;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;

import br.ufpa.dsai.estilomarcado.agendamento.model.Atendimento;
import br.ufpa.dsai.estilomarcado.agendamento.model.AtendimentoStatus;

/**
 * Evento de dominio publicado quando a equipe registra ou corrige o
 * comparecimento. E publicado dentro da transacao: quem consome deve usar
 * {@code @TransactionalEventListener} para agir so depois do commit, e
 * {@link #eventoId()} (o id em {@code agendamento_evento}) como chave de
 * idempotencia. Na correcao, {@link #estadoAnterior()} traz o resultado
 * substituido, para quem consome desfazer o efeito anterior.
 */
public sealed interface ComparecimentoRegistrado
        permits ComparecimentoRegistrado.AtendimentoRealizado, ComparecimentoRegistrado.FaltaRegistrada {

    Dados dados();

    default Long eventoId() { return dados().eventoId(); }

    default AtendimentoStatus estadoAnterior() { return dados().estadoAnterior(); }

    /** Verdadeiro quando o evento substitui um resultado registrado antes. */
    default boolean correcao() { return estadoAnterior().registrado(); }

    /** Fotografia do atendimento no momento do registro. */
    record Dados(Long eventoId, Long atendimentoId, Long clienteId, Long clienteUsuarioId,
                 Long unidadeId, Long profissionalId, Long servicoId, String servicoNome,
                 BigDecimal precoAcordado, LocalDateTime inicio, String fusoHorario,
                 Instant registradoEm, Long registradoPorId, AtendimentoStatus estadoAnterior) {}

    /** O cliente compareceu: base para pontos de fidelidade e beneficio de indicacao. */
    record AtendimentoRealizado(Dados dados) implements ComparecimentoRegistrado {}

    /** O cliente faltou: nao gera pontos nem libera beneficio. */
    record FaltaRegistrada(Dados dados) implements ComparecimentoRegistrado {}

    static ComparecimentoRegistrado de(Long eventoId, Atendimento a, AtendimentoStatus estadoAnterior) {
        var cliente = a.getCliente();
        Dados dados = new Dados(eventoId, a.getId(), cliente.getId(),
                cliente.getUsuario() == null ? null : cliente.getUsuario().getId(),
                a.getProfissional().getUnidade().getId(), a.getProfissional().getId(), a.getServico().getId(),
                a.getServicoNome(), a.getPrecoAcordado(), a.getInicio(), a.getFusoHorarioAgendamento(),
                a.getRegistradoEm(), a.getRegistradoPor().getId(), estadoAnterior);
        return switch (a.getStatus()) {
            case REALIZADO -> new AtendimentoRealizado(dados);
            case NAO_COMPARECEU -> new FaltaRegistrada(dados);
            default -> throw new IllegalStateException("atendimento sem resultado de comparecimento");
        };
    }
}
