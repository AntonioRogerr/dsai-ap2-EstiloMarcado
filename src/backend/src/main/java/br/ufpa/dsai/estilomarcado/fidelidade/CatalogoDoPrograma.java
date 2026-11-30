package br.ufpa.dsai.estilomarcado.fidelidade;

import org.springframework.stereotype.Component;

import br.ufpa.dsai.estilomarcado.catalogo.model.CategoriaServico;
import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;
import br.ufpa.dsai.estilomarcado.catalogo.model.VariacaoServico;
import br.ufpa.dsai.estilomarcado.catalogo.repository.CategoriaServicoRepository;
import br.ufpa.dsai.estilomarcado.catalogo.repository.ServicoRepository;
import br.ufpa.dsai.estilomarcado.catalogo.repository.VariacaoServicoRepository;

/**
 * Confere que os servicos, variacoes e categorias citados por uma regra sao do
 * estabelecimento, ativos ou nao, e devolve os nomes para a fotografia.
 */
@Component
public class CatalogoDoPrograma {

    private final ServicoRepository servicos;
    private final VariacaoServicoRepository variacoes;
    private final CategoriaServicoRepository categorias;

    public CatalogoDoPrograma(ServicoRepository servicos, VariacaoServicoRepository variacoes,
                              CategoriaServicoRepository categorias) {
        this.servicos = servicos;
        this.variacoes = variacoes;
        this.categorias = categorias;
    }

    /** Ids e nomes do alvo de um bonus: servico, servico e variacao, ou categoria. */
    public record Alvo(Long servicoId, String servicoNome, Long variacaoId, String variacaoNome, Long categoriaId,
                       String categoriaNome) {

        /** Alvo de servico ou de variacao. */
        public Alvo(Long servicoId, String servicoNome, Long variacaoId, String variacaoNome) {
            this(servicoId, servicoNome, variacaoId, variacaoNome, null, null);
        }
    }

    /** Alvo de um bonus da regra, conferido contra o estabelecimento. */
    public Alvo alvo(Long estabelecimentoId, RegraDeFidelidade.Bonus bonus) {
        if (bonus.daCategoria()) {
            CategoriaServico categoria = categoria(estabelecimentoId, bonus.categoriaId());
            return new Alvo(null, null, null, null, categoria.getId(), categoria.getNome());
        }
        return alvo(estabelecimentoId, bonus.servicoId(), bonus.variacaoId());
    }

    /** Recusa (400) servico de outro estabelecimento e variacao de outro servico. */
    public Alvo alvo(Long estabelecimentoId, Long servicoId, Long variacaoId) {
        Servico servico = servico(estabelecimentoId, servicoId);
        if (variacaoId == null) {
            return new Alvo(servico.getId(), servico.getNome(), null, null);
        }
        VariacaoServico variacao = variacoes.findById(variacaoId)
                .filter(encontrada -> encontrada.getServico().getId().equals(servicoId))
                .orElseThrow(() -> new IllegalArgumentException(
                        "variacao " + variacaoId + " nao pertence ao servico " + servicoId));
        return new Alvo(servico.getId(), servico.getNome(), variacao.getId(), variacao.getNome());
    }

    /** A categoria, desde que seja de uma filial do estabelecimento. */
    public CategoriaServico categoria(Long estabelecimentoId, Long categoriaId) {
        return categorias.findById(categoriaId)
                .filter(categoria -> categoria.getUnidade().getEstabelecimento().getId().equals(estabelecimentoId))
                .orElseThrow(() -> new IllegalArgumentException(
                        "categoria " + categoriaId + " nao pertence ao estabelecimento"));
    }

    /** O servico, desde que seja de uma filial do estabelecimento. */
    public Servico servico(Long estabelecimentoId, Long servicoId) {
        return servicos.findById(servicoId)
                .filter(servico -> servico.getUnidade().getEstabelecimento().getId().equals(estabelecimentoId))
                .orElseThrow(() -> new IllegalArgumentException(
                        "servico " + servicoId + " nao pertence ao estabelecimento"));
    }
}
