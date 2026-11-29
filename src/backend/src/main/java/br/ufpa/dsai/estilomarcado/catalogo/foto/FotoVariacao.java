package br.ufpa.dsai.estilomarcado.catalogo.foto;

import java.time.Instant;

import jakarta.persistence.*;

import br.ufpa.dsai.estilomarcado.catalogo.model.VariacaoServico;

/**
 * Foto de uma variacao de servico. Guarda so os metadados da imagem ja
 * validada; os bytes ficam no {@link ArmazenamentoDeFotos} sob {@code arquivo}.
 */
@Entity
@Table(name = "foto_variacao")
public class FotoVariacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "variacao_id", nullable = false, updatable = false)
    private VariacaoServico variacao;

    @Column(nullable = false, length = 64, updatable = false)
    private String arquivo;

    @Column(name = "tipo_conteudo", nullable = false, length = 20, updatable = false)
    private String tipoConteudo;

    @Column(name = "tamanho_bytes", nullable = false, updatable = false)
    private int tamanhoBytes;

    @Column(nullable = false, updatable = false)
    private int largura;

    @Column(nullable = false, updatable = false)
    private int altura;

    @Column(name = "texto_alternativo", nullable = false, length = 200)
    private String textoAlternativo;

    @Column(nullable = false)
    private int ordem;

    @Column(nullable = false)
    private boolean capa;

    @Column(name = "criada_em", nullable = false, updatable = false)
    private Instant criadaEm;

    protected FotoVariacao() {
        // Construtor protegido exigido pelo JPA.
    }

    public FotoVariacao(VariacaoServico variacao, String arquivo, ImagemValidada imagem, String textoAlternativo,
                        int ordem, Instant criadaEm) {
        this.variacao = variacao;
        this.arquivo = arquivo;
        this.tipoConteudo = imagem.tipoConteudo();
        this.tamanhoBytes = imagem.bytes().length;
        this.largura = imagem.largura();
        this.altura = imagem.altura();
        this.textoAlternativo = textoAlternativo;
        this.ordem = ordem;
        this.criadaEm = criadaEm;
    }

    public void descrever(String novoTextoAlternativo, int novaOrdem) {
        this.textoAlternativo = novoTextoAlternativo;
        this.ordem = novaOrdem;
    }

    public void marcarCapa(boolean ehCapa) { this.capa = ehCapa; }

    public boolean isCapa() { return capa; }

    public int getOrdem() { return ordem; }

    public String getTextoAlternativo() { return textoAlternativo; }

    public int getAltura() { return altura; }

    public int getLargura() { return largura; }

    public int getTamanhoBytes() { return tamanhoBytes; }

    public String getTipoConteudo() { return tipoConteudo; }

    public String getArquivo() { return arquivo; }

    public VariacaoServico getVariacao() { return variacao; }

    public Instant getCriadaEm() { return criadaEm; }

    public Long getId() { return id; }
}
