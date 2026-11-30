package br.ufpa.dsai.estilomarcado.relatorio;

import java.text.Collator;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

import br.ufpa.dsai.estilomarcado.relatorio.PeriodoDoRelatorio.Faixa;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoRepository.Celula;

/**
 * Soma as celulas da consulta nas visoes do relatorio. As taxas de cada linha
 * sao recalculadas das contagens somadas, nunca pela media de percentuais.
 */
public final class MontagemDoRelatorio {

    /** Linha das visoes por profissional e por servico. */
    public record Linha(long id, String nome, Indicadores indicadores) {}

    /** Linha da visao por periodo. */
    public record LinhaDoPeriodo(LocalDate inicio, LocalDate fim, Indicadores indicadores) {}

    private static final Comparator<Linha> POR_NOME;

    static {
        Collator portugues = Collator.getInstance(Locale.of("pt", "BR"));
        portugues.setStrength(Collator.SECONDARY);
        POR_NOME = Comparator.comparing(Linha::nome, portugues).thenComparingLong(Linha::id);
    }

    private final List<Celula> celulas;

    MontagemDoRelatorio(List<Celula> celulas) {
        this.celulas = List.copyOf(celulas);
    }

    Indicadores total() {
        return celulas.stream().map(Celula::indicadores).reduce(Indicadores.ZERO, Indicadores::somar);
    }

    List<Linha> porProfissional() {
        return agrupar(Celula::profissionalId, Celula::profissionalNome);
    }

    List<Linha> porServico() {
        return agrupar(Celula::servicoId, Celula::servicoNome);
    }

    /** Uma linha por faixa do periodo, inclusive as faixas sem atendimento. */
    List<LinhaDoPeriodo> porPeriodo(PeriodoDoRelatorio periodo, Agrupamento agrupamento) {
        List<Faixa> faixas = periodo.faixas(agrupamento);
        Indicadores[] somas = new Indicadores[faixas.size()];
        java.util.Arrays.fill(somas, Indicadores.ZERO);
        for (Celula celula : celulas) {
            int indice = indiceDaFaixa(faixas, celula.dia());
            if (indice >= 0) {
                somas[indice] = somas[indice].somar(celula.indicadores());
            }
        }
        List<LinhaDoPeriodo> linhas = new ArrayList<>(faixas.size());
        for (int i = 0; i < faixas.size(); i++) {
            linhas.add(new LinhaDoPeriodo(faixas.get(i).inicio(), faixas.get(i).fim(), somas[i]));
        }
        return linhas;
    }

    private List<Linha> agrupar(Function<Celula, Long> id, Function<Celula, String> nome) {
        Map<Long, Linha> linhas = new LinkedHashMap<>();
        for (Celula celula : celulas) {
            linhas.merge(id.apply(celula), new Linha(id.apply(celula), nome.apply(celula), celula.indicadores()),
                    (atual, nova) -> new Linha(atual.id(), atual.nome(), atual.indicadores().somar(nova.indicadores())));
        }
        return linhas.values().stream().sorted(POR_NOME).toList();
    }

    /** Busca binaria: as faixas estao em ordem e nao se sobrepoem. */
    private static int indiceDaFaixa(List<Faixa> faixas, LocalDate dia) {
        int baixo = 0;
        int alto = faixas.size() - 1;
        while (baixo <= alto) {
            int meio = (baixo + alto) >>> 1;
            Faixa faixa = faixas.get(meio);
            if (faixa.contem(dia)) {
                return meio;
            }
            if (dia.isBefore(faixa.inicio())) {
                alto = meio - 1;
            } else {
                baixo = meio + 1;
            }
        }
        return -1;
    }
}
