package br.ufpa.dsai.estilomarcado.catalogo.api.dto;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import br.ufpa.dsai.estilomarcado.catalogo.condicao.CondicoesEfetivas;
import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;

/**
 * Representacao de um servico retornada pela API.
 */
public class ServicoResponse {

    private Long id;
    private Long unidadeId;
    private String unidadeNome;
    private String nome;
    private String descricao;
    private Integer duracaoMinutos;
    private BigDecimal preco;
    private Integer intervaloMinutos;
    private boolean ativo;
    private Long categoriaId;
    private String categoriaNome;
    private List<ProfissionalResumo> profissionais;

    /** Resposta com as condicoes do proprio servico para todos os profissionais. */
    public static ServicoResponse from(Servico servico) {
        return from(servico, Map.of());
    }

    /** Resposta com as condicoes efetivas de cada profissional; quem falta no mapa usa as do servico. */
    public static ServicoResponse from(Servico servico, Map<Long, CondicoesEfetivas> condicoes) {
        CondicoesEfetivas padrao = CondicoesEfetivas.doServico(servico);
        ServicoResponse response = new ServicoResponse();
        response.id = servico.getId();
        response.unidadeId = servico.getUnidade().getId();
        response.unidadeNome = servico.getUnidade().getNome();
        response.nome = servico.getNome();
        response.descricao = servico.getDescricao();
        response.duracaoMinutos = servico.getDuracaoMinutos();
        response.preco = servico.getPreco();
        response.intervaloMinutos = servico.getIntervaloMinutos();
        response.ativo = servico.isAtivo();
        if (servico.getCategoria() != null) {
            response.categoriaId = servico.getCategoria().getId();
            response.categoriaNome = servico.getCategoria().getNome();
        }
        response.profissionais = servico.getProfissionais().stream()
                .map(p -> {
                    CondicoesEfetivas dele = condicoes.getOrDefault(p.getId(), padrao);
                    return new ProfissionalResumo(p.getId(), p.getNome(), p.isAtivo(), dele.preco(),
                            dele.duracaoMinutos());
                })
                .sorted(Comparator.comparing(ProfissionalResumo::nome))
                .toList();
        return response;
    }

    public static ServicoResponse fromPublico(Servico servico, Map<Long, CondicoesEfetivas> condicoes) {
        ServicoResponse response = from(servico, condicoes);
        response.profissionais = response.profissionais.stream()
                .filter(ProfissionalResumo::ativo)
                .toList();
        return response;
    }

    public Long getId() {
        return id;
    }

    public Long getUnidadeId() {
        return unidadeId;
    }

    public String getUnidadeNome() {
        return unidadeNome;
    }

    public String getNome() {
        return nome;
    }

    public String getDescricao() {
        return descricao;
    }

    public Integer getDuracaoMinutos() {
        return duracaoMinutos;
    }

    public BigDecimal getPreco() {
        return preco;
    }

    public Integer getIntervaloMinutos() {
        return intervaloMinutos;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public Long getCategoriaId() {
        return categoriaId;
    }

    public String getCategoriaNome() {
        return categoriaNome;
    }

    public List<ProfissionalResumo> getProfissionais() {
        return profissionais;
    }
}
