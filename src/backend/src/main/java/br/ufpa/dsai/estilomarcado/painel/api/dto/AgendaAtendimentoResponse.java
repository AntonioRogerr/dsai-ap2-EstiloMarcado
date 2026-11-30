package br.ufpa.dsai.estilomarcado.painel.api.dto;

import java.time.Instant;
import java.time.LocalDateTime;

import br.ufpa.dsai.estilomarcado.agendamento.model.Atendimento;

/**
 * Item da agenda exibido no painel profissional.
 */
public record AgendaAtendimentoResponse(
        Long id,
        LocalDateTime inicio,
        LocalDateTime fim,
        String servico,
        String cliente,
        String status,
        boolean pendenteRegistro,
        Instant registradoEm,
        String observacao,
        Instant corrigivelAte) {

    /**
     * Monta o item; {@code agora} decide se o atendimento ja esta pendente de
     * registro e {@code corrigivelAte} e o fim do prazo de correcao, se houver registro.
     */
    public static AgendaAtendimentoResponse from(Atendimento atendimento, Instant agora, Instant corrigivelAte) {
        return new AgendaAtendimentoResponse(
                atendimento.getId(),
                atendimento.getInicio(),
                atendimento.getInicio().plusMinutes(atendimento.getDuracaoMinutos()),
                atendimento.getServicoNome(),
                atendimento.getCliente().getNome(),
                atendimento.getStatus().name(),
                atendimento.pendenteDeRegistro(agora),
                atendimento.getRegistradoEm(),
                atendimento.getObservacao(),
                corrigivelAte);
    }
}
