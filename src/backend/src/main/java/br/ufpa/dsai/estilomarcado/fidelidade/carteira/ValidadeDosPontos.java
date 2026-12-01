package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.time.Duration;
import java.time.Instant;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Em quantos dias os pontos de um estabelecimento vencem; sem dias, nao vencem. */
@Entity
@Table(name = "validade_pontos")
public class ValidadeDosPontos {

    public static final int DIAS_MINIMOS = 1;
    public static final int DIAS_MAXIMOS = 1825;

    @Id
    @Column(name = "estabelecimento_id")
    private Long estabelecimentoId;

    private Integer dias;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "atualizada_por", nullable = false)
    private Usuario atualizadaPor;

    @Column(name = "atualizada_em", nullable = false)
    private Instant atualizadaEm;

    protected ValidadeDosPontos() {
        // Construtor protegido exigido pelo JPA.
    }

    public ValidadeDosPontos(Long estabelecimentoId) {
        this.estabelecimentoId = estabelecimentoId;
    }

    public void alterar(Integer dias, Usuario autor, Instant agora) {
        this.dias = dias;
        this.atualizadaPor = autor;
        this.atualizadaEm = agora;
    }

    /** Vencimento de um credito feito no instante, ou nulo quando os pontos nao vencem. */
    public static Instant vencimento(Integer dias, Instant credito) {
        return dias == null ? null : credito.plus(Duration.ofDays(dias));
    }

    public Long getEstabelecimentoId() { return estabelecimentoId; }
    public Integer getDias() { return dias; }
    public Usuario getAtualizadaPor() { return atualizadaPor; }
    public Instant getAtualizadaEm() { return atualizadaEm; }
}
