package br.ufpa.dsai.estilomarcado.catalogo.service;

import java.util.List;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.catalogo.api.dto.CategoriaServicoRequest;
import br.ufpa.dsai.estilomarcado.catalogo.api.dto.CategoriaServicoResponse;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.ConflitoException;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RecursoNaoEncontradoException;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RegraDeNegocioException;
import br.ufpa.dsai.estilomarcado.catalogo.model.CategoriaServico;
import br.ufpa.dsai.estilomarcado.catalogo.model.Unidade;
import br.ufpa.dsai.estilomarcado.catalogo.repository.CategoriaServicoRepository;
import br.ufpa.dsai.estilomarcado.catalogo.repository.UnidadeRepository;

/**
 * Cadastro das categorias que agrupam os servicos de uma filial.
 *
 * <p>A permissao (administrador da propria filial) e conferida no controller,
 * como no catalogo de servicos; aqui ficam as regras do dado.</p>
 */
@Service
public class CategoriaServicoService {

    private final CategoriaServicoRepository categorias;
    private final UnidadeRepository unidades;

    public CategoriaServicoService(CategoriaServicoRepository categorias, UnidadeRepository unidades) {
        this.categorias = categorias;
        this.unidades = unidades;
    }

    @Transactional
    public CategoriaServicoResponse criar(Long unidadeId, CategoriaServicoRequest request) {
        Unidade unidade = unidades.findById(unidadeId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("filial nao encontrada"));
        exigirAtiva(unidade);
        String nome = NomeDoCatalogo.normalizar(request.nome());
        garantirNomeUnico(unidadeId, nome, null);

        CategoriaServico categoria = new CategoriaServico(unidade, nome);
        aplicar(categoria, nome, request);
        return CategoriaServicoResponse.from(categorias.save(categoria));
    }

    @Transactional
    public CategoriaServicoResponse atualizar(Long id, CategoriaServicoRequest request) {
        CategoriaServico categoria = buscarEntidade(id);
        exigirAtiva(categoria.getUnidade());
        String nome = NomeDoCatalogo.normalizar(request.nome());
        garantirNomeUnico(categoria.getUnidade().getId(), nome, id);

        aplicar(categoria, nome, request);
        return CategoriaServicoResponse.from(categorias.save(categoria));
    }

    @Transactional
    public CategoriaServicoResponse alterarAtiva(Long id, boolean ativa) {
        CategoriaServico categoria = buscarEntidade(id);
        exigirAtiva(categoria.getUnidade());
        categoria.setAtiva(ativa);
        return CategoriaServicoResponse.from(categorias.save(categoria));
    }

    @Transactional(readOnly = true)
    public List<CategoriaServicoResponse> listar(Long unidadeId) {
        unidades.findById(unidadeId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("filial nao encontrada"));
        return categorias.findByUnidadeIdOrderByOrdemAscNomeAscIdAsc(unidadeId).stream()
                .map(CategoriaServicoResponse::from)
                .toList();
    }

    /** Filial dona da categoria, usada pelo controller para conferir a permissao. */
    @Transactional(readOnly = true)
    public Long unidadeDa(Long id) {
        return buscarEntidade(id).getUnidade().getId();
    }

    /**
     * Resolve a categoria que um servico da filial vai usar. {@code null}
     * significa "sem categoria"; categoria de outra filial e recusada.
     */
    @Transactional(readOnly = true)
    public CategoriaServico paraServico(Long unidadeId, Long categoriaId) {
        if (categoriaId == null) {
            return null;
        }
        CategoriaServico categoria = buscarEntidade(categoriaId);
        if (!categoria.getUnidade().getId().equals(unidadeId)) {
            throw new RegraDeNegocioException("a categoria deve pertencer a mesma filial do servico");
        }
        return categoria;
    }

    private CategoriaServico buscarEntidade(Long id) {
        return categorias.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("categoria " + id + " nao encontrada"));
    }

    private void aplicar(CategoriaServico categoria, String nome, CategoriaServicoRequest request) {
        categoria.atualizar(nome, NomeDoCatalogo.descricao(request.descricao()),
                NomeDoCatalogo.ordem(request.ordem()));
    }

    private void garantirNomeUnico(Long unidadeId, String nome, Long idIgnorado) {
        boolean repetido = idIgnorado == null
                ? categorias.existsByUnidadeIdAndNomeIgnoreCase(unidadeId, nome)
                : categorias.existsByUnidadeIdAndNomeIgnoreCaseAndIdNot(unidadeId, nome, idIgnorado);
        if (repetido) {
            throw new ConflitoException("ja existe uma categoria com o nome '" + nome + "' nesta filial");
        }
    }

    private void exigirAtiva(Unidade unidade) {
        if (!unidade.isAtiva()) {
            throw new AccessDeniedException("filial inativa");
        }
    }
}
