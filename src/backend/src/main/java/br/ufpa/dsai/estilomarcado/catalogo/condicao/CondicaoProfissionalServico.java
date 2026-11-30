package br.ufpa.dsai.estilomarcado.catalogo.condicao;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.*;

/**
 * Condicoes proprias de um profissional habilitado num servico. Cada campo
 * nulo volta ao valor do servico; quem combina os dois e
 * {@link CondicoesDoAtendimento}.
 */
@Entity
@Table(name = "condicao_profissional_servico")
public class CondicaoProfissionalServico {

    @EmbeddedId
    private Chave chave;

    @Column(precision = 12, scale = 2)
    private BigDecimal preco;

    @Column(name = "duracao_minutos")
    private Integer duracaoMinutos;

    @Column(name = "intervalo_minutos")
    private Integer intervaloMinutos;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    protected CondicaoProfissionalServico() {
        // Construtor protegido exigido pelo JPA.
    }

    public CondicaoProfissionalServico(Long servicoId, Long profissionalId) {
        this.chave = new Chave(servicoId, profissionalId);
    }

    public void definir(BigDecimal novoPreco, Integer novaDuracao, Integer novoIntervalo, Instant quando) {
        this.preco = novoPreco;
        this.duracaoMinutos = novaDuracao;
        this.intervaloMinutos = novoIntervalo;
        this.atualizadoEm = quando;
    }

    public Long getServicoId() { return chave.servicoId; }

    public Long getProfissionalId() { return chave.profissionalId; }

    public BigDecimal getPreco() { return preco; }

    public Integer getDuracaoMinutos() { return duracaoMinutos; }

    public Integer getIntervaloMinutos() { return intervaloMinutos; }

    public Instant getAtualizadoEm() { return atualizadoEm; }

    /** Chave composta: a mesma da habilitacao em {@code servico_profissional}. */
    @Embeddable
    public static class Chave implements Serializable {

        @Column(name = "servico_id", nullable = false)
        private Long servicoId;

        @Column(name = "profissional_id", nullable = false)
        private Long profissionalId;

        protected Chave() {
            // Construtor protegido exigido pelo JPA.
        }

        public Chave(Long servicoId, Long profissionalId) {
            this.servicoId = servicoId;
            this.profissionalId = profissionalId;
        }

        @Override
        public boolean equals(Object outro) {
            return outro instanceof Chave chave
                    && servicoId.equals(chave.servicoId) && profissionalId.equals(chave.profissionalId);
        }

        @Override
        public int hashCode() {
            return 31 * servicoId.hashCode() + profissionalId.hashCode();
        }
    }
}
