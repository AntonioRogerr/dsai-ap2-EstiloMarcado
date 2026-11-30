package br.ufpa.dsai.estilomarcado.fidelidade;

import java.util.List;

/**
 * Resultado do calculo de pontos de um atendimento.
 *
 * @param motivo       por que o total e o que e
 * @param total        pontos do atendimento, ja com o teto aplicado
 * @param bruto        soma das linhas antes do teto
 * @param tetoAplicado verdadeiro quando o teto da versao cortou a soma
 * @param linhas       de onde vem cada ponto; linhas com zero nao aparecem
 */
public record PontosCalculados(Motivo motivo, long total, long bruto, boolean tetoAplicado, List<Linha> linhas) {

    public PontosCalculados {
        linhas = List.copyOf(linhas);
    }

    /** Resultado sem pontos e sem linhas, pelo motivo informado. */
    static PontosCalculados nenhum(Motivo motivo) {
        return new PontosCalculados(motivo, 0, 0, false, List.of());
    }

    public enum Motivo {
        /** A versao vigente deu pontos ao atendimento. */
        PONTUADO,
        /** A versao vigente esta ativa, mas nada nela se aplica ao atendimento. */
        SEM_PONTOS,
        /** O atendimento nao foi registrado como realizado. */
        NAO_REALIZADO,
        /** O estabelecimento nao tinha versao vigente no instante. */
        SEM_REGRA,
        /** A versao vigente e uma pausa do programa. */
        PROGRAMA_PAUSADO
    }

    public enum TipoDeLinha { ATENDIMENTO, VALOR, BONUS_SERVICO, BONUS_VARIACAO, BONUS_CATEGORIA }

    /**
     * Uma parcela do total.
     *
     * @param quantidade quantas faixas completas de valor; 1 nas outras linhas
     */
    public record Linha(TipoDeLinha tipo, long quantidade, long pontos) {}
}
