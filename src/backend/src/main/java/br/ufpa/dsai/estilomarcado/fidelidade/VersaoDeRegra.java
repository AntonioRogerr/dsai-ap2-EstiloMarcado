package br.ufpa.dsai.estilomarcado.fidelidade;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.catalogo.model.Estabelecimento;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

/**
 * Versao das regras de fidelidade de um estabelecimento, valida a partir de
 * {@link #getVigenteDesde()} ate o inicio da proxima versao nao cancelada.
 * Depois de publicada, so muda pelo cancelamento.
 */
@Entity
@Table(name = "regra_fidelidade_versao")
public class VersaoDeRegra {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estabelecimento_id", nullable = false, updatable = false)
    private Estabelecimento estabelecimento;

    @Column(nullable = false, updatable = false)
    private int numero;

    @Column(name = "programa_ativo", nullable = false, updatable = false)
    private boolean programaAtivo;

    @Column(name = "pontos_por_atendimento", nullable = false, updatable = false)
    private int pontosPorAtendimento;

    @Column(name = "pontos_por_faixa", nullable = false, updatable = false)
    private int pontosPorFaixa;

    @Column(name = "valor_da_faixa", precision = 12, scale = 2, updatable = false)
    private BigDecimal valorDaFaixa;

    @Column(name = "limite_por_atendimento", updatable = false)
    private Integer limitePorAtendimento;

    @Column(name = "vigente_desde", nullable = false, updatable = false)
    private Instant vigenteDesde;

    @Column(length = 500, updatable = false)
    private String motivo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "criada_por", nullable = false, updatable = false)
    private Usuario criadaPor;

    @Column(name = "criada_em", nullable = false, updatable = false)
    private Instant criadaEm;

    @Column(name = "cancelada_em")
    private Instant canceladaEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancelada_por")
    private Usuario canceladaPor;

    @OneToMany(mappedBy = "versao", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<BonusDaVersao> bonus = new ArrayList<>();

    protected VersaoDeRegra() {
        // Construtor protegido exigido pelo JPA.
    }

    public VersaoDeRegra(Estabelecimento estabelecimento, int numero, RegraDeFidelidade regra,
                         Instant vigenteDesde, String motivo, Usuario criadaPor, Instant criadaEm) {
        this.estabelecimento = estabelecimento;
        this.numero = numero;
        this.programaAtivo = regra.programaAtivo();
        this.pontosPorAtendimento = regra.pontosPorAtendimento();
        this.pontosPorFaixa = regra.pontosPorFaixa();
        this.valorDaFaixa = regra.valorDaFaixa();
        this.limitePorAtendimento = regra.limitePorAtendimento();
        this.vigenteDesde = vigenteDesde;
        this.motivo = motivo;
        this.criadaPor = criadaPor;
        this.criadaEm = criadaEm;
    }

    /** Acrescenta um bonus com os nomes do catalogo no momento da publicacao. */
    public void adicionarBonus(Long servicoId, String servicoNome, Long variacaoId, String variacaoNome, int pontos) {
        bonus.add(new BonusDaVersao(this, servicoId, servicoNome, variacaoId, variacaoNome, pontos));
    }

    public void cancelar(Usuario autor, Instant agora) {
        this.canceladaPor = autor;
        this.canceladaEm = agora;
    }

    public boolean isCancelada() {
        return canceladaEm != null;
    }

    /** A configuracao desta versao, sem nada de persistencia, para o calculo. */
    public RegraDeFidelidade regra() {
        return new RegraDeFidelidade(programaAtivo, pontosPorAtendimento, pontosPorFaixa, valorDaFaixa,
                limitePorAtendimento, bonus.stream().map(BonusDaVersao::comoBonus).toList());
    }

    /** O que a linha do tempo precisa para saber a vigencia desta versao. */
    public LinhaDoTempo.Marco marco() {
        return new LinhaDoTempo.Marco(numero, vigenteDesde, isCancelada());
    }

    public Long getId() { return id; }
    public Estabelecimento getEstabelecimento() { return estabelecimento; }
    public int getNumero() { return numero; }
    public boolean isProgramaAtivo() { return programaAtivo; }
    public int getPontosPorAtendimento() { return pontosPorAtendimento; }
    public int getPontosPorFaixa() { return pontosPorFaixa; }
    public BigDecimal getValorDaFaixa() { return valorDaFaixa; }
    public Integer getLimitePorAtendimento() { return limitePorAtendimento; }
    public Instant getVigenteDesde() { return vigenteDesde; }
    public String getMotivo() { return motivo; }
    public Usuario getCriadaPor() { return criadaPor; }
    public Instant getCriadaEm() { return criadaEm; }
    public Instant getCanceladaEm() { return canceladaEm; }
    public Usuario getCanceladaPor() { return canceladaPor; }
    public List<BonusDaVersao> getBonus() { return Collections.unmodifiableList(bonus); }
}
