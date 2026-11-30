package br.ufpa.dsai.estilomarcado.fidelidade;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * Compara, atendimento a atendimento, os pontos pela versao que valia no
 * inicio de cada um com os pontos de uma proposta, e agrega por filial,
 * servico e dia. Calculo puro: quem chama busca os atendimentos e as versoes.
 */
public final class ImpactoDaProposta {

    private ImpactoDaProposta() {
    }

    /**
     * Atendimento realizado do periodo, com o dia local, o instante do inicio
     * e a categoria atual do servico.
     */
    public record Realizado(Long atendimentoId, String filial, Long servicoId, String servicoNome, BigDecimal preco,
                            LocalDate dia, Instant inicio, Long categoriaId) {

        /** Atendimento de servico sem categoria. */
        public Realizado(Long atendimentoId, String filial, Long servicoId, String servicoNome, BigDecimal preco,
                         LocalDate dia, Instant inicio) {
            this(atendimentoId, filial, servicoId, servicoNome, preco, dia, inicio, null);
        }
    }

    /**
     * @param semPontosAtual    atendimentos que hoje valem zero
     * @param semPontosProposta atendimentos que valeriam zero pela proposta
     * @param tetoNaProposta    atendimentos que bateriam no teto da proposta
     */
    public record Numeros(long atendimentos, long atual, long proposta, long diferenca, long semPontosAtual,
                          long semPontosProposta, long tetoNaProposta) {}

    public record Grupo(String nome, Numeros numeros) {}

    public record Dia(LocalDate data, Numeros numeros) {}

    public record Resultado(LocalDate de, LocalDate ate, Numeros total, List<Grupo> porFilial,
                            List<Grupo> porServico, List<Dia> porDia) {}

    /**
     * @param vigente regra que valia no instante, ou nulo quando nao havia versao
     */
    public static Resultado calcular(LocalDate de, LocalDate ate, List<Realizado> realizados,
                                     Function<Instant, RegraDeFidelidade> vigente, RegraDeFidelidade proposta) {
        Acumulador total = new Acumulador();
        Map<String, Acumulador> porFilial = new TreeMap<>();
        Map<String, Acumulador> porServico = new TreeMap<>();
        Map<LocalDate, Acumulador> porDia = new LinkedHashMap<>();
        for (LocalDate dia = de; !dia.isAfter(ate); dia = dia.plusDays(1)) {
            porDia.put(dia, new Acumulador());
        }
        for (Realizado realizado : realizados) {
            CalculoDePontos.Atendido atendido = new CalculoDePontos.Atendido(true, realizado.servicoId(), null,
                    realizado.categoriaId(), realizado.preco());
            PontosCalculados atual = CalculoDePontos.calcular(vigente.apply(realizado.inicio()), atendido);
            PontosCalculados novo = CalculoDePontos.calcular(proposta, atendido);
            total.somar(atual, novo);
            porFilial.computeIfAbsent(realizado.filial(), nome -> new Acumulador()).somar(atual, novo);
            porServico.computeIfAbsent(realizado.servicoNome(), nome -> new Acumulador()).somar(atual, novo);
            Acumulador doDia = porDia.get(realizado.dia());
            if (doDia != null) {
                doDia.somar(atual, novo);
            }
        }
        return new Resultado(de, ate, total.numeros(), grupos(porFilial), grupos(porServico),
                porDia.entrySet().stream().map(dia -> new Dia(dia.getKey(), dia.getValue().numeros())).toList());
    }

    private static List<Grupo> grupos(Map<String, Acumulador> mapa) {
        return mapa.entrySet().stream()
                .map(grupo -> new Grupo(grupo.getKey(), grupo.getValue().numeros()))
                .sorted(Comparator.comparing(Grupo::nome, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static final class Acumulador {
        private long atendimentos;
        private long atual;
        private long proposta;
        private long semPontosAtual;
        private long semPontosProposta;
        private long tetoNaProposta;

        void somar(PontosCalculados pontosAtuais, PontosCalculados pontosPropostos) {
            atendimentos++;
            atual += pontosAtuais.total();
            proposta += pontosPropostos.total();
            semPontosAtual += pontosAtuais.total() == 0 ? 1 : 0;
            semPontosProposta += pontosPropostos.total() == 0 ? 1 : 0;
            tetoNaProposta += pontosPropostos.tetoAplicado() ? 1 : 0;
        }

        Numeros numeros() {
            return new Numeros(atendimentos, atual, proposta, proposta - atual, semPontosAtual, semPontosProposta,
                    tetoNaProposta);
        }
    }
}
