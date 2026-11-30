package br.ufpa.dsai.estilomarcado.fidelidade;

import java.math.BigDecimal;
import java.util.List;

/**
 * Configuracao de uma versao do programa, sem persistencia: e o que o calculo
 * de pontos recebe, tanto de uma versao publicada quanto de uma proposta.
 *
 * @param programaAtivo        {@code false} numa pausa, que nao da pontos
 * @param pontosPorAtendimento pontos fixos por atendimento realizado
 * @param pontosPorFaixa       pontos por faixa completa de valor gasto
 * @param valorDaFaixa         tamanho da faixa; nulo quando a faixa nao da pontos
 * @param limitePorAtendimento teto opcional do total de um atendimento
 * @param bonus                bonus por servico ou por variacao
 */
public record RegraDeFidelidade(boolean programaAtivo, int pontosPorAtendimento, int pontosPorFaixa,
                                BigDecimal valorDaFaixa, Integer limitePorAtendimento, List<Bonus> bonus) {

    public RegraDeFidelidade {
        bonus = bonus == null ? List.of() : List.copyOf(bonus);
    }

    /** Versao de pausa: o programa continua existindo, mas nenhum atendimento ganha pontos. */
    public static RegraDeFidelidade pausa() {
        return new RegraDeFidelidade(false, 0, 0, null, null, List.of());
    }

    /**
     * Bonus para um servico ({@code variacaoId} nulo), para uma variacao
     * especifica do servico ou para uma categoria ({@code servicoId} nulo).
     */
    public record Bonus(Long servicoId, Long variacaoId, Long categoriaId, int pontos) {

        /** Bonus de servico ou de variacao. */
        public Bonus(Long servicoId, Long variacaoId, int pontos) {
            this(servicoId, variacaoId, null, pontos);
        }

        public static Bonus daCategoria(Long categoriaId, int pontos) {
            return new Bonus(null, null, categoriaId, pontos);
        }

        public boolean daVariacao() {
            return variacaoId != null;
        }

        public boolean daCategoria() {
            return categoriaId != null;
        }
    }
}
