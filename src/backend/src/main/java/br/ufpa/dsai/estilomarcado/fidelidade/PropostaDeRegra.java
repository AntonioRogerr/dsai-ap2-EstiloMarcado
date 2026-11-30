package br.ufpa.dsai.estilomarcado.fidelidade;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Pedido de publicacao de uma versao, ou proposta usada na simulacao. Campos
 * numericos ausentes valem zero; {@code programaAtivo} ausente vale verdadeiro.
 */
public record PropostaDeRegra(Instant vigenteDesde, Boolean programaAtivo, Integer pontosPorAtendimento,
                              Integer pontosPorFaixa, BigDecimal valorDaFaixa, Integer limitePorAtendimento,
                              List<BonusProposto> bonus, String motivo) {

    public record BonusProposto(Long servicoId, Long variacaoId, Integer pontos) {}
}
