package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.time.Instant;

import br.ufpa.dsai.estilomarcado.agendamento.model.Atendimento;
import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.fidelidade.VersaoDeRegra;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Lancamento imutavel do extrato. {@link #getPontos()} tem sinal: o credito
 * soma e os outros tipos subtraem. Nada aqui muda depois de gravado.
 */
@Entity
@Table(name = "lancamento_pontos")
public class LancamentoDePontos {

    public enum Tipo {
        CREDITO, DEBITO, ESTORNO, EXPIRACAO;

        /** Sinal dos pontos deste tipo no saldo. */
        int sinal() {
            return this == CREDITO ? 1 : -1;
        }
    }

    public enum Origem { ATENDIMENTO, AJUSTE, VALIDADE }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "carteira_id", nullable = false, updatable = false)
    private CarteiraDePontos carteira;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private Tipo tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private Origem origem;

    @Column(nullable = false, updatable = false)
    private long pontos;

    @Column(name = "saldo_apos", nullable = false, updatable = false)
    private long saldoApos;

    @Column(name = "ocorrido_em", nullable = false, updatable = false)
    private Instant ocorridoEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "atendimento_id", updatable = false)
    private Atendimento atendimento;

    @Column(name = "evento_id", updatable = false)
    private Long eventoId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "versao_regra_id", updatable = false)
    private VersaoDeRegra versaoRegra;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "estorna_id", updatable = false)
    private LancamentoDePontos estorna;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lote_id", updatable = false)
    private LoteDePontos lote;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "autor_id", updatable = false)
    private Usuario autor;

    @Column(length = 500, updatable = false)
    private String motivo;

    protected LancamentoDePontos() {
        // Construtor protegido exigido pelo JPA.
    }

    LancamentoDePontos(CarteiraDePontos carteira, Movimento movimento, long saldoApos, Instant ocorridoEm) {
        this.carteira = carteira;
        this.tipo = movimento.tipo();
        this.origem = movimento.origem();
        this.pontos = movimento.tipo().sinal() * movimento.pontos();
        this.saldoApos = saldoApos;
        this.ocorridoEm = ocorridoEm;
        this.atendimento = movimento.atendimento();
        this.eventoId = movimento.eventoId();
        this.versaoRegra = movimento.versao();
        this.estorna = movimento.estorna();
        this.lote = movimento.lote();
        this.autor = movimento.autor();
        this.motivo = movimento.motivo();
    }

    public Long getId() { return id; }
    public CarteiraDePontos getCarteira() { return carteira; }
    public Tipo getTipo() { return tipo; }
    public Origem getOrigem() { return origem; }
    public long getPontos() { return pontos; }
    public long getSaldoApos() { return saldoApos; }
    public Instant getOcorridoEm() { return ocorridoEm; }
    public Atendimento getAtendimento() { return atendimento; }
    public Long getEventoId() { return eventoId; }
    public VersaoDeRegra getVersaoRegra() { return versaoRegra; }
    public LancamentoDePontos getEstorna() { return estorna; }
    public LoteDePontos getLote() { return lote; }
    public Usuario getAutor() { return autor; }
    public String getMotivo() { return motivo; }
}
