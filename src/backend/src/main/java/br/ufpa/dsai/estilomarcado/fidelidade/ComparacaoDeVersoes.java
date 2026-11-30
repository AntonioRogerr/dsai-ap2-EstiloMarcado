package br.ufpa.dsai.estilomarcado.fidelidade;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

import br.ufpa.dsai.estilomarcado.fidelidade.VersaoDeRegraResponse.BonusResponse;

/** O que mudou de uma versao para outra: campos da regra e bonus. Calculo puro. */
public final class ComparacaoDeVersoes {

    private ComparacaoDeVersoes() {
    }

    /** Um campo da regra com o valor antes e depois. */
    public record Mudanca(String campo, Object antes, Object depois) {}

    /**
     * Bonus que mudou: {@code antes} nulo quando foi incluido e {@code depois}
     * nulo quando foi removido.
     */
    public record BonusMudado(String alvo, Long servicoId, Long variacaoId, Long categoriaId, Integer antes,
                              Integer depois) {}

    public record Comparacao(int de, int para, List<Mudanca> campos, List<BonusMudado> bonus) {}

    private static final Map<String, Function<VersaoDeRegraResponse, Object>> CAMPOS = new LinkedHashMap<>();

    static {
        CAMPOS.put("programaAtivo", VersaoDeRegraResponse::programaAtivo);
        CAMPOS.put("pontosPorAtendimento", VersaoDeRegraResponse::pontosPorAtendimento);
        CAMPOS.put("pontosPorFaixa", VersaoDeRegraResponse::pontosPorFaixa);
        CAMPOS.put("valorDaFaixa", VersaoDeRegraResponse::valorDaFaixa);
        CAMPOS.put("limitePorAtendimento", VersaoDeRegraResponse::limitePorAtendimento);
    }

    public static Comparacao comparar(VersaoDeRegraResponse de, VersaoDeRegraResponse para) {
        List<Mudanca> campos = new ArrayList<>();
        CAMPOS.forEach((campo, leitura) -> {
            Object antes = leitura.apply(de);
            Object depois = leitura.apply(para);
            if (!iguais(antes, depois)) {
                campos.add(new Mudanca(campo, antes, depois));
            }
        });
        return new Comparacao(de.numero(), para.numero(), campos, bonus(de.bonus(), para.bonus()));
    }

    private static List<BonusMudado> bonus(List<BonusResponse> antes, List<BonusResponse> depois) {
        Map<List<Long>, BonusResponse> porAlvoAntes = porAlvo(antes);
        Map<List<Long>, BonusResponse> porAlvoDepois = porAlvo(depois);
        Set<List<Long>> alvos = new LinkedHashSet<>(porAlvoAntes.keySet());
        alvos.addAll(porAlvoDepois.keySet());
        List<BonusMudado> mudados = new ArrayList<>();
        for (List<Long> alvo : alvos) {
            BonusResponse velho = porAlvoAntes.get(alvo);
            BonusResponse novo = porAlvoDepois.get(alvo);
            Integer pontosAntes = velho == null ? null : velho.pontos();
            Integer pontosDepois = novo == null ? null : novo.pontos();
            if (!Objects.equals(pontosAntes, pontosDepois)) {
                mudados.add(new BonusMudado(nome(novo != null ? novo : velho), alvo.get(0), alvo.get(1), alvo.get(2),
                        pontosAntes, pontosDepois));
            }
        }
        mudados.sort(Comparator.comparing(BonusMudado::alvo, String.CASE_INSENSITIVE_ORDER));
        return mudados;
    }

    private static Map<List<Long>, BonusResponse> porAlvo(List<BonusResponse> bonus) {
        Map<List<Long>, BonusResponse> mapa = new LinkedHashMap<>();
        bonus.forEach(b -> mapa.put(Arrays.asList(b.servicoId(), b.variacaoId(), b.categoriaId()), b));
        return mapa;
    }

    /** Nome legivel do alvo, como a tela mostra no historico. */
    static String nome(BonusResponse bonus) {
        if (bonus.categoriaId() != null) {
            return "Categoria " + bonus.categoriaNome();
        }
        return bonus.variacaoId() == null ? bonus.servicoNome() : bonus.servicoNome() + " - " + bonus.variacaoNome();
    }

    /** Valores iguais; numeros decimais comparados pelo valor, sem olhar a escala. */
    private static boolean iguais(Object antes, Object depois) {
        if (antes instanceof java.math.BigDecimal a && depois instanceof java.math.BigDecimal b) {
            return a.compareTo(b) == 0;
        }
        return Objects.equals(antes, depois);
    }
}
