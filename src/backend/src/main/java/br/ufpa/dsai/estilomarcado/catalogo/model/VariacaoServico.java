package br.ufpa.dsai.estilomarcado.catalogo.model;

import java.math.BigDecimal;

import jakarta.persistence.*;

/**
 * Uma forma de executar um servico, como "Degrade" para o servico "Corte".
 *
 * <p>Tem descricao, preco, duracao e intervalo proprios para o cliente
 * comparar as opcoes. A reserva continua sendo do servico, entao mudar uma
 * variacao nao altera as condicoes gravadas nos atendimentos ja marcados.
 * O servico e fixado na criacao.</p>
 */
@Entity
@Table(name = "variacao_servico")
public class VariacaoServico {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "servico_id", nullable = false, updatable = false)
    private Servico servico;

    @Column(nullable = false, length = 80)
    private String nome;

    @Column(length = 1000)
    private String descricao;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal preco;

    @Column(name = "duracao_minutos", nullable = false)
    private int duracaoMinutos;

    @Column(name = "intervalo_minutos")
    private Integer intervaloMinutos;

    @Column(nullable = false)
    private int ordem;

    @Column(nullable = false)
    private boolean ativa = true;

    protected VariacaoServico() {
        // Construtor protegido exigido pelo JPA.
    }

    public VariacaoServico(Servico servico, String nome, BigDecimal preco, int duracaoMinutos) {
        this.servico = servico;
        this.nome = nome;
        this.preco = preco;
        this.duracaoMinutos = duracaoMinutos;
    }

    /** Troca o que o cliente ve e paga; os valores chegam ja validados. */
    public void atualizar(String novoNome, String novaDescricao, BigDecimal novoPreco,
                          int novaDuracao, Integer novoIntervalo, int novaOrdem) {
        this.nome = novoNome;
        this.descricao = novaDescricao;
        this.preco = novoPreco;
        this.duracaoMinutos = novaDuracao;
        this.intervaloMinutos = novoIntervalo;
        this.ordem = novaOrdem;
    }

    public void setAtiva(boolean ativa) { this.ativa = ativa; }

    public boolean isAtiva() { return ativa; }

    public Servico getServico() { return servico; }

    public String getNome() { return nome; }

    public String getDescricao() { return descricao; }

    public BigDecimal getPreco() { return preco; }

    public int getDuracaoMinutos() { return duracaoMinutos; }

    public Integer getIntervaloMinutos() { return intervaloMinutos; }

    public int getOrdem() { return ordem; }

    public Long getId() { return id; }
}
