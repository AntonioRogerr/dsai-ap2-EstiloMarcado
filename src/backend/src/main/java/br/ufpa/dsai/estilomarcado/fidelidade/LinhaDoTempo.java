package br.ufpa.dsai.estilomarcado.fidelidade;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Vigencia das versoes de um estabelecimento. Uma versao nao cancelada vale
 * de {@code inicio} (inclusive) ate o inicio da proxima versao nao cancelada
 * (exclusive); a ultima vale sem fim. Versao cancelada nunca vale.
 */
public final class LinhaDoTempo {

    public enum Situacao { PROGRAMADA, VIGENTE, ENCERRADA, CANCELADA }

    /** O que a vigencia precisa de uma versao. */
    public record Marco(int numero, Instant inicio, boolean cancelada) {}

    private final List<Marco> validos;

    public LinhaDoTempo(List<Marco> marcos) {
        this.validos = marcos.stream()
                .filter(marco -> !marco.cancelada())
                .sorted(Comparator.comparing(Marco::inicio))
                .toList();
    }

    /** Versao que vale no instante: a de maior inicio ate ele. */
    public Optional<Marco> vigenteEm(Instant instante) {
        Marco vigente = null;
        for (Marco marco : validos) {
            if (marco.inicio().isAfter(instante)) {
                break;
            }
            vigente = marco;
        }
        return Optional.ofNullable(vigente);
    }

    /** Fim exclusivo da versao, ou vazio enquanto nenhuma outra a substitui. Cancelada nao tem fim. */
    public Optional<Instant> fimDe(Marco marco) {
        if (marco.cancelada()) {
            return Optional.empty();
        }
        return validos.stream()
                .map(Marco::inicio)
                .filter(inicio -> inicio.isAfter(marco.inicio()))
                .findFirst();
    }

    public Situacao situacao(Marco marco, Instant agora) {
        if (marco.cancelada()) {
            return Situacao.CANCELADA;
        }
        if (marco.inicio().isAfter(agora)) {
            return Situacao.PROGRAMADA;
        }
        return fimDe(marco).filter(fim -> !fim.isAfter(agora)).isPresent() ? Situacao.ENCERRADA : Situacao.VIGENTE;
    }
}
