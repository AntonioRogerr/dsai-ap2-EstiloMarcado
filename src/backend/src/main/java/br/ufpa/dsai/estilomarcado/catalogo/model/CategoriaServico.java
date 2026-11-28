package br.ufpa.dsai.estilomarcado.catalogo.model;

import jakarta.persistence.*;

/**
 * Agrupamento de servicos de uma filial, como "Cabelo" ou "Barba".
 *
 * <p>A categoria nao participa da agenda: desativa-la nao desativa os
 * servicos dela, que apenas deixam de aparecer agrupados no catalogo
 * publico. A filial e fixada na criacao.</p>
 */
@Entity
@Table(name = "categoria_servico")
public class CategoriaServico {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private boolean ativa = true;

    @Column(nullable = false)
    private int ordem;

    @Column(nullable = false, length = 80)
    private String nome;

    @Column(length = 500)
    private String descricao;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_id", nullable = false, updatable = false)
    private Unidade unidade;

    protected CategoriaServico() {
        // Construtor protegido exigido pelo JPA.
    }

    public CategoriaServico(Unidade unidade, String nome) {
        this.unidade = unidade;
        this.nome = nome;
    }

    /** Troca os dados exibidos; nome e descricao chegam ja normalizados. */
    public void atualizar(String novoNome, String novaDescricao, int novaOrdem) {
        this.nome = novoNome;
        this.descricao = novaDescricao;
        this.ordem = novaOrdem;
    }

    public void setAtiva(boolean ativa) { this.ativa = ativa; }

    public boolean isAtiva() { return ativa; }

    public int getOrdem() { return ordem; }

    public String getNome() { return nome; }

    public String getDescricao() { return descricao; }

    public Unidade getUnidade() { return unidade; }

    public Long getId() { return id; }
}
