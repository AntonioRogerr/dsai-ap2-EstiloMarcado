package br.ufpa.dsai.estilomarcado.regressao;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * Relogio dos testes que comeca parado num instante e so anda quando o teste
 * manda. Permite reservar no futuro e depois chegar ao horario do atendimento
 * sem gravar dados por fora da API.
 */
public final class RelogioAjustavel extends Clock {

    private final Instant inicial;
    private volatile Instant agora;

    public RelogioAjustavel(Instant inicial) {
        this.inicial = inicial;
        this.agora = inicial;
    }

    /** Volta ao instante inicial; chamado antes de cada teste. */
    public void reiniciar() {
        agora = inicial;
    }

    public void irPara(Instant instante) {
        agora = instante;
    }

    public void avancar(Duration duracao) {
        agora = agora.plus(duracao);
    }

    @Override
    public Instant instant() {
        return agora;
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zona) {
        throw new UnsupportedOperationException("o relogio dos testes fica sempre em UTC");
    }
}
