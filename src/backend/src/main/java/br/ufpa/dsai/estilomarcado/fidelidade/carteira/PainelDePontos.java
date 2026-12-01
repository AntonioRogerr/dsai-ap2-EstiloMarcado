package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Origem;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo;

/**
 * Soma pura do movimento das carteiras de um estabelecimento num periodo,
 * no total e por dia local. Nao consulta banco: recebe os lancamentos.
 */
public final class PainelDePontos {

    private PainelDePontos() {
    }

    /** O que o painel precisa de um lancamento; {@code pontos} com sinal. */
    public record Lancado(Tipo tipo, Origem origem, long pontos, Instant ocorridoEm, Long atendimentoId) {}

    /**
     * Movimento somado. Os pontos de cada tipo sao positivos; {@code liquido}
     * e a soma com sinal.
     */
    public record Movimento(long creditados, long creditadosPorAtendimento, long creditadosPorAjuste,
                            long debitados, long estornados, long expirados, long liquido, long lancamentos,
                            long atendimentosCreditados) {

        static final Movimento VAZIO = new Movimento(0, 0, 0, 0, 0, 0, 0, 0, 0);
    }

    public record Dia(LocalDate data, Movimento movimento) {}

    public record MaiorSaldo(Long clienteId, String clienteNome, long saldo) {}

    /**
     * Situacao das carteiras agora, sem depender do periodo.
     *
     * @param emCirculacao  soma dos saldos positivos
     * @param saldoNegativo soma dos saldos negativos (zero ou menos)
     * @param vencendo      pontos que vencem nos proximos 30 dias
     */
    public record Situacao(long emCirculacao, long saldoNegativo, long carteiras, long carteirasComSaldo,
                           long vencendo, List<MaiorSaldo> maioresSaldos) {}

    public record Resultado(LocalDate de, LocalDate ate, String fusoHorario, Movimento total, List<Dia> porDia,
                            Situacao agora) {}

    /** Soma os lancamentos; atendimentos creditados contam uma vez cada. */
    public static Movimento somar(List<Lancado> lancados) {
        long creditadosPorAtendimento = 0;
        long creditadosPorAjuste = 0;
        long debitados = 0;
        long estornados = 0;
        long expirados = 0;
        long liquido = 0;
        Set<Long> atendimentos = new HashSet<>();
        for (Lancado lancado : lancados) {
            long valor = Math.abs(lancado.pontos());
            liquido += lancado.pontos();
            switch (lancado.tipo()) {
                case CREDITO -> {
                    if (lancado.origem() == Origem.ATENDIMENTO) {
                        creditadosPorAtendimento += valor;
                        atendimentos.add(lancado.atendimentoId());
                    } else {
                        creditadosPorAjuste += valor;
                    }
                }
                case DEBITO -> debitados += valor;
                case ESTORNO -> estornados += valor;
                case EXPIRACAO -> expirados += valor;
            }
        }
        return new Movimento(creditadosPorAtendimento + creditadosPorAjuste, creditadosPorAtendimento,
                creditadosPorAjuste, debitados, estornados, expirados, liquido, lancados.size(),
                atendimentos.size());
    }

    /** Um dia para cada data do periodo, com zeros nos dias sem lancamento. */
    public static List<Dia> porDia(LocalDate de, LocalDate ate, ZoneId fuso, List<Lancado> lancados) {
        Map<LocalDate, List<Lancado>> doDia = new LinkedHashMap<>();
        for (LocalDate data = de; !data.isAfter(ate); data = data.plusDays(1)) {
            doDia.put(data, new ArrayList<>());
        }
        for (Lancado lancado : lancados) {
            List<Lancado> dia = doDia.get(lancado.ocorridoEm().atZone(fuso).toLocalDate());
            if (dia != null) {
                dia.add(lancado);
            }
        }
        return doDia.entrySet().stream()
                .map(dia -> new Dia(dia.getKey(), dia.getValue().isEmpty() ? Movimento.VAZIO : somar(dia.getValue())))
                .toList();
    }

    /** Primeiro instante do dia {@code de} e o fim exclusivo do dia {@code ate}, no fuso. */
    public static Instant[] limites(LocalDate de, LocalDate ate, ZoneId fuso) {
        return new Instant[] {de.atStartOfDay(fuso).toInstant(), ate.plusDays(1).atStartOfDay(fuso).toInstant()};
    }
}
