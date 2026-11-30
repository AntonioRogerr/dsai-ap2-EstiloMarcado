package br.ufpa.dsai.estilomarcado.fidelidade;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import br.ufpa.dsai.estilomarcado.fidelidade.PropostaDeRegra.BonusProposto;

/**
 * Regras de forma de uma proposta, sem banco: limites dos numeros, faixa
 * completa, pausa sem pontos, bonus sem repeticao e inicio da vigencia. Erros
 * viram {@link IllegalArgumentException} (400).
 */
public final class ValidacaoDaProposta {

    static final int MAXIMO_PONTOS = 10_000;
    static final int MAXIMO_LIMITE = 100_000;
    static final int MAXIMO_BONUS = 50;
    static final int LIMITE_MOTIVO = 500;
    static final BigDecimal MENOR_FAIXA = new BigDecimal("0.01");
    static final BigDecimal MAIOR_FAIXA = new BigDecimal("100000.00");
    static final Duration ANTECEDENCIA_MAXIMA = Duration.ofDays(365);

    private ValidacaoDaProposta() {
    }

    /** Converte a proposta na regra que ela descreve, ou recusa com a primeira falha. */
    public static RegraDeFidelidade regra(PropostaDeRegra proposta) {
        if (proposta == null) {
            throw new IllegalArgumentException("regra obrigatoria");
        }
        boolean ativo = !Boolean.FALSE.equals(proposta.programaAtivo());
        int porAtendimento = pontos(proposta.pontosPorAtendimento(), 0, "pontosPorAtendimento");
        int porFaixa = pontos(proposta.pontosPorFaixa(), 0, "pontosPorFaixa");
        BigDecimal faixa = proposta.valorDaFaixa();
        Integer limite = proposta.limitePorAtendimento();
        List<BonusProposto> bonus = proposta.bonus() == null ? List.of() : proposta.bonus();

        if (!ativo) {
            if (porAtendimento > 0 || porFaixa > 0 || faixa != null || limite != null || !bonus.isEmpty()) {
                throw new IllegalArgumentException("a pausa do programa nao pode ter pontos, faixa, limite ou bonus");
            }
            return RegraDeFidelidade.pausa();
        }
        validarFaixa(porFaixa, faixa);
        if (limite != null && (limite < 1 || limite > MAXIMO_LIMITE)) {
            throw new IllegalArgumentException("limitePorAtendimento deve estar entre 1 e " + MAXIMO_LIMITE);
        }
        List<RegraDeFidelidade.Bonus> convertidos = bonus(bonus);
        if (porAtendimento == 0 && porFaixa == 0 && convertidos.isEmpty()) {
            throw new IllegalArgumentException("a regra precisa dar pontos por atendimento, por valor ou por bonus");
        }
        return new RegraDeFidelidade(true, porAtendimento, porFaixa,
                faixa == null ? null : faixa.setScale(2), limite, convertidos);
    }

    /**
     * Inicio da vigencia em segundos inteiros: o pedido, ou agora quando
     * omitido. Recusa inicio no passado e alem de 365 dias.
     */
    public static Instant inicio(Instant pedido, Instant agora) {
        Instant referencia = agora.truncatedTo(ChronoUnit.SECONDS);
        if (pedido == null) {
            return referencia;
        }
        Instant inicio = pedido.truncatedTo(ChronoUnit.SECONDS);
        if (inicio.isBefore(referencia)) {
            throw new IllegalArgumentException("a vigencia nao pode comecar no passado");
        }
        if (inicio.isAfter(referencia.plus(ANTECEDENCIA_MAXIMA))) {
            throw new IllegalArgumentException("a vigencia pode comecar no maximo 365 dias a frente");
        }
        return inicio;
    }

    /** Motivo aparado; vazio vira nulo e mais de 500 caracteres e recusado. */
    public static String motivo(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String limpo = texto.trim();
        if (limpo.length() > LIMITE_MOTIVO) {
            throw new IllegalArgumentException("motivo excede " + LIMITE_MOTIVO + " caracteres");
        }
        return limpo;
    }

    private static void validarFaixa(int porFaixa, BigDecimal faixa) {
        if (porFaixa > 0 && faixa == null) {
            throw new IllegalArgumentException("valorDaFaixa obrigatorio quando ha pontosPorFaixa");
        }
        if (porFaixa == 0 && faixa != null) {
            throw new IllegalArgumentException("valorDaFaixa so pode ser informado com pontosPorFaixa");
        }
        if (faixa != null && (faixa.scale() > 2 || faixa.compareTo(MENOR_FAIXA) < 0
                || faixa.compareTo(MAIOR_FAIXA) > 0)) {
            throw new IllegalArgumentException("valorDaFaixa deve estar entre 0,01 e 100.000,00, com ate 2 casas");
        }
    }

    private static List<RegraDeFidelidade.Bonus> bonus(List<BonusProposto> bonus) {
        if (bonus.size() > MAXIMO_BONUS) {
            throw new IllegalArgumentException("no maximo " + MAXIMO_BONUS + " bonus por versao");
        }
        Set<List<Long>> alvos = new HashSet<>();
        return bonus.stream().map(item -> {
            exigirUmAlvo(item);
            int pontos = pontos(item.pontos(), 1, "pontos do bonus");
            if (!alvos.add(Arrays.asList(item.servicoId(), item.variacaoId(), item.categoriaId()))) {
                throw new IllegalArgumentException("bonus repetido para " + nomeDoAlvo(item));
            }
            return new RegraDeFidelidade.Bonus(item.servicoId(), item.variacaoId(), item.categoriaId(), pontos);
        }).toList();
    }

    /** Cada bonus tem um alvo so: servico (com variacao opcional) ou categoria. */
    private static void exigirUmAlvo(BonusProposto item) {
        if (item == null || (item.servicoId() == null && item.categoriaId() == null)) {
            throw new IllegalArgumentException("servicoId ou categoriaId obrigatorio em cada bonus");
        }
        if (item.servicoId() != null && item.categoriaId() != null) {
            throw new IllegalArgumentException("o bonus vale para um servico ou para uma categoria, nao os dois");
        }
        if (item.categoriaId() != null && item.variacaoId() != null) {
            throw new IllegalArgumentException("bonus de categoria nao leva variacao");
        }
    }

    private static String nomeDoAlvo(BonusProposto item) {
        if (item.categoriaId() != null) {
            return "a categoria " + item.categoriaId();
        }
        return "o servico " + item.servicoId() + (item.variacaoId() == null ? "" : " e a variacao " + item.variacaoId());
    }

    private static int pontos(Integer valor, int minimo, String campo) {
        int pontos = Objects.requireNonNullElse(valor, 0);
        if (valor == null && minimo > 0) {
            throw new IllegalArgumentException(campo + " obrigatorio");
        }
        if (pontos < minimo || pontos > MAXIMO_PONTOS) {
            throw new IllegalArgumentException(campo + " deve estar entre " + minimo + " e " + MAXIMO_PONTOS);
        }
        return pontos;
    }
}
