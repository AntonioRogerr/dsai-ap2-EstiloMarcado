package br.ufpa.dsai.estilomarcado.fidelidade;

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
 * Bonus de uma versao para um servico, uma variacao dele ou uma categoria. Guarda os
 * ids e os nomes, sem relacionamento com as entidades do catalogo: a versao e
 * uma fotografia e nao acompanha mudancas posteriores.
 */
@Entity
@Table(name = "regra_fidelidade_bonus")
public class BonusDaVersao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "versao_id", nullable = false, updatable = false)
    private VersaoDeRegra versao;

    @Column(name = "servico_id", updatable = false)
    private Long servicoId;

    @Column(name = "servico_nome", length = 120, updatable = false)
    private String servicoNome;

    @Column(name = "variacao_id", updatable = false)
    private Long variacaoId;

    @Column(name = "variacao_nome", length = 80, updatable = false)
    private String variacaoNome;

    @Column(name = "categoria_id", updatable = false)
    private Long categoriaId;

    @Column(name = "categoria_nome", length = 80, updatable = false)
    private String categoriaNome;

    @Column(nullable = false, updatable = false)
    private int pontos;

    protected BonusDaVersao() {
        // Construtor protegido exigido pelo JPA.
    }

    BonusDaVersao(VersaoDeRegra versao, CatalogoDoPrograma.Alvo alvo, int pontos) {
        this.versao = versao;
        this.servicoId = alvo.servicoId();
        this.servicoNome = alvo.servicoNome();
        this.variacaoId = alvo.variacaoId();
        this.variacaoNome = alvo.variacaoNome();
        this.categoriaId = alvo.categoriaId();
        this.categoriaNome = alvo.categoriaNome();
        this.pontos = pontos;
    }

    RegraDeFidelidade.Bonus comoBonus() {
        return new RegraDeFidelidade.Bonus(servicoId, variacaoId, categoriaId, pontos);
    }

    public Long getId() { return id; }
    public Long getServicoId() { return servicoId; }
    public String getServicoNome() { return servicoNome; }
    public Long getVariacaoId() { return variacaoId; }
    public String getVariacaoNome() { return variacaoNome; }
    public Long getCategoriaId() { return categoriaId; }
    public String getCategoriaNome() { return categoriaNome; }
    public int getPontos() { return pontos; }
}
