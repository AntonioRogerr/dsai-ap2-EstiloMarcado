package br.ufpa.dsai.estilomarcado.fidelidade;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import br.ufpa.dsai.estilomarcado.fidelidade.PontosCalculados.Linha;
import br.ufpa.dsai.estilomarcado.fidelidade.PontosCalculados.Motivo;
import br.ufpa.dsai.estilomarcado.fidelidade.PontosCalculados.TipoDeLinha;

/**
 * Calculo puro dos pontos de um atendimento por uma versao de regra. Nao
 * consulta banco nem relogio: quem chama escolhe a versao vigente.
 */
public final class CalculoDePontos {

    private CalculoDePontos() {
    }

    /**
     * O que o calculo precisa saber do atendimento.
     *
     * @param realizado  verdadeiro so para atendimento registrado como REALIZADO
     * @param variacaoId  variacao escolhida, ou nulo quando nao se sabe
     * @param categoriaId categoria do servico, ou nulo quando ele nao tem
     * @param preco       preco acordado na reserva
     */
    public record Atendido(boolean realizado, Long servicoId, Long variacaoId, Long categoriaId, BigDecimal preco) {

        /** Atendimento de servico sem categoria. */
        public Atendido(boolean realizado, Long servicoId, Long variacaoId, BigDecimal preco) {
            this(realizado, servicoId, variacaoId, null, preco);
        }
    }

    /**
     * Pontos do atendimento pela regra vigente no inicio dele.
     *
     * @param regra a regra vigente, ou nulo quando nao havia versao vigente
     */
    public static PontosCalculados calcular(RegraDeFidelidade regra, Atendido atendido) {
        if (!atendido.realizado()) {
            return PontosCalculados.nenhum(Motivo.NAO_REALIZADO);
        }
        if (regra == null) {
            return PontosCalculados.nenhum(Motivo.SEM_REGRA);
        }
        if (!regra.programaAtivo()) {
            return PontosCalculados.nenhum(Motivo.PROGRAMA_PAUSADO);
        }
        List<Linha> linhas = new ArrayList<>();
        adicionar(linhas, TipoDeLinha.ATENDIMENTO, 1, regra.pontosPorAtendimento());
        long faixas = faixasCompletas(atendido.preco(), regra.valorDaFaixa());
        adicionar(linhas, TipoDeLinha.VALOR, faixas, faixas * regra.pontosPorFaixa());
        bonusMaisEspecifico(regra, atendido).ifPresent(bonus -> adicionar(linhas, tipo(bonus), 1, bonus.pontos()));

        long bruto = linhas.stream().mapToLong(Linha::pontos).sum();
        Integer limite = regra.limitePorAtendimento();
        boolean tetoAplicado = limite != null && bruto > limite;
        long total = tetoAplicado ? limite : bruto;
        return new PontosCalculados(total > 0 ? Motivo.PONTUADO : Motivo.SEM_PONTOS, total, bruto, tetoAplicado,
                linhas);
    }

    /**
     * Quantas faixas completas cabem no preco. Sem faixa configurada, sem
     * preco ou com preco negativo, nenhuma.
     */
    static long faixasCompletas(BigDecimal preco, BigDecimal valorDaFaixa) {
        if (preco == null || valorDaFaixa == null || preco.signum() <= 0 || valorDaFaixa.signum() <= 0) {
            return 0;
        }
        return preco.divide(valorDaFaixa, 0, RoundingMode.DOWN).longValueExact();
    }

    /**
     * O bonus da variacao do atendimento, se houver; senao, o do servico;
     * senao, o da categoria do servico. O bonus de variacao so vale para o
     * servico a que pertence.
     */
    static Optional<RegraDeFidelidade.Bonus> bonusMaisEspecifico(RegraDeFidelidade regra, Atendido atendido) {
        Optional<RegraDeFidelidade.Bonus> daVariacao = atendido.servicoId() == null || atendido.variacaoId() == null
                ? Optional.empty()
                : primeiro(regra, b -> atendido.servicoId().equals(b.servicoId())
                        && atendido.variacaoId().equals(b.variacaoId()));
        return daVariacao
                .or(() -> atendido.servicoId() == null ? Optional.empty()
                        : primeiro(regra, b -> !b.daVariacao() && atendido.servicoId().equals(b.servicoId())))
                .or(() -> atendido.categoriaId() == null ? Optional.empty()
                        : primeiro(regra, b -> atendido.categoriaId().equals(b.categoriaId())));
    }

    private static Optional<RegraDeFidelidade.Bonus> primeiro(RegraDeFidelidade regra,
                                                              Predicate<RegraDeFidelidade.Bonus> criterio) {
        return regra.bonus().stream().filter(criterio).findFirst();
    }

    private static TipoDeLinha tipo(RegraDeFidelidade.Bonus bonus) {
        if (bonus.daCategoria()) {
            return TipoDeLinha.BONUS_CATEGORIA;
        }
        return bonus.daVariacao() ? TipoDeLinha.BONUS_VARIACAO : TipoDeLinha.BONUS_SERVICO;
    }

    private static void adicionar(List<Linha> linhas, TipoDeLinha tipo, long quantidade, long pontos) {
        if (pontos > 0) {
            linhas.add(new Linha(tipo, quantidade, pontos));
        }
    }
}
