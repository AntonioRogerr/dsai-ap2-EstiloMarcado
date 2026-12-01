package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

/**
 * O que resta de um credito e quando vence. Debitos, estornos e expiracoes
 * consomem os lotes; o lote so diminui.
 */
@Entity
@Table(name = "lote_pontos")
public class LoteDePontos {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "carteira_id", nullable = false, updatable = false)
    private CarteiraDePontos carteira;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "credito_id", nullable = false, updatable = false)
    private LancamentoDePontos credito;

    @Column(nullable = false, updatable = false)
    private long pontos;

    @Column(nullable = false)
    private long restante;

    @Column(name = "vence_em", updatable = false)
    private Instant venceEm;

    protected LoteDePontos() {
        // Construtor protegido exigido pelo JPA.
    }

    LoteDePontos(CarteiraDePontos carteira, LancamentoDePontos credito, long pontos, Instant venceEm) {
        if (pontos <= 0) {
            throw new IllegalArgumentException("lote sem pontos");
        }
        this.carteira = carteira;
        this.credito = credito;
        this.pontos = pontos;
        this.restante = pontos;
        this.venceEm = venceEm;
    }

    /** Tira ate {@code maximo} pontos do lote e devolve quanto tirou. */
    long consumir(long maximo) {
        long tirado = Math.min(restante, Math.max(0, maximo));
        restante -= tirado;
        return tirado;
    }

    boolean vencidoEm(Instant instante) {
        return venceEm != null && !venceEm.isAfter(instante);
    }

    public Long getId() { return id; }
    public CarteiraDePontos getCarteira() { return carteira; }
    public LancamentoDePontos getCredito() { return credito; }
    public long getPontos() { return pontos; }
    public long getRestante() { return restante; }
    public Instant getVenceEm() { return venceEm; }
}
