package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.time.Instant;

import br.ufpa.dsai.estilomarcado.agendamento.model.Cliente;
import br.ufpa.dsai.estilomarcado.catalogo.model.Estabelecimento;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Pontos de um cliente num estabelecimento. O saldo e a soma dos lancamentos;
 * so muda pela {@link MovimentacaoDePontos}, com a linha travada.
 */
@Entity
@Table(name = "carteira_pontos")
public class CarteiraDePontos {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false, updatable = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estabelecimento_id", nullable = false, updatable = false)
    private Estabelecimento estabelecimento;

    @Column(nullable = false)
    private long saldo;

    @Column(name = "criada_em", nullable = false, updatable = false)
    private Instant criadaEm;

    @Column(name = "atualizada_em", nullable = false)
    private Instant atualizadaEm;

    protected CarteiraDePontos() {
        // Construtor protegido exigido pelo JPA.
    }

    /** Soma os pontos (com sinal) ao saldo e devolve o saldo novo. */
    long aplicar(long pontos, Instant agora) {
        this.saldo = Math.addExact(saldo, pontos);
        this.atualizadaEm = agora;
        return saldo;
    }

    /** Quanto o saldo esta abaixo de zero, ou zero. */
    long deficit() {
        return saldo < 0 ? -saldo : 0;
    }

    public Long getId() { return id; }
    public Cliente getCliente() { return cliente; }
    public Estabelecimento getEstabelecimento() { return estabelecimento; }
    public long getSaldo() { return saldo; }
    public Instant getCriadaEm() { return criadaEm; }
    public Instant getAtualizadaEm() { return atualizadaEm; }
}
