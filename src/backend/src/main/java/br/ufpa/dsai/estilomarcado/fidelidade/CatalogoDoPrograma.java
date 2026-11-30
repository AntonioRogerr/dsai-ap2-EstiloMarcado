package br.ufpa.dsai.estilomarcado.fidelidade;

import org.springframework.stereotype.Component;

import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;
import br.ufpa.dsai.estilomarcado.catalogo.model.VariacaoServico;
import br.ufpa.dsai.estilomarcado.catalogo.repository.ServicoRepository;
import br.ufpa.dsai.estilomarcado.catalogo.repository.VariacaoServicoRepository;

/**
 * Confere que os servicos e variacoes citados por uma regra sao do
 * estabelecimento, ativos ou nao, e devolve os nomes para a fotografia.
 */
@Component
public class CatalogoDoPrograma {

    private final ServicoRepository servicos;
    private final VariacaoServicoRepository variacoes;

    public CatalogoDoPrograma(ServicoRepository servicos, VariacaoServicoRepository variacoes) {
        this.servicos = servicos;
        this.variacoes = variacoes;
    }

    /** Nomes do alvo de um bonus; {@code variacaoNome} e nulo no bonus de servico. */
    public record Alvo(Long servicoId, String servicoNome, Long variacaoId, String variacaoNome) {}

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

    /** O servico, desde que seja de uma filial do estabelecimento. */
    public Servico servico(Long estabelecimentoId, Long servicoId) {
        return servicos.findById(servicoId)
                .filter(servico -> servico.getUnidade().getEstabelecimento().getId().equals(estabelecimentoId))
                .orElseThrow(() -> new IllegalArgumentException(
                        "servico " + servicoId + " nao pertence ao estabelecimento"));
    }
}
