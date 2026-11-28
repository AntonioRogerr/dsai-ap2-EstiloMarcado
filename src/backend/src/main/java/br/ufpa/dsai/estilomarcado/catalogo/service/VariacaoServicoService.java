package br.ufpa.dsai.estilomarcado.catalogo.service;

import java.util.List;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.catalogo.api.dto.VariacaoServicoRequest;
import br.ufpa.dsai.estilomarcado.catalogo.api.dto.VariacaoServicoResponse;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.ConflitoException;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RecursoNaoEncontradoException;
import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;
import br.ufpa.dsai.estilomarcado.catalogo.model.VariacaoServico;
import br.ufpa.dsai.estilomarcado.catalogo.repository.ServicoRepository;
import br.ufpa.dsai.estilomarcado.catalogo.repository.VariacaoServicoRepository;

/**
 * Variacoes de um servico (degrade, social, infantil...). A permissao do
 * administrador da filial e conferida no controller.
 */
@Service
public class VariacaoServicoService {

    private final VariacaoServicoRepository variacoes;
    private final ServicoRepository servicos;

    public VariacaoServicoService(VariacaoServicoRepository variacoes, ServicoRepository servicos) {
        this.variacoes = variacoes;
        this.servicos = servicos;
    }

    @Transactional
    public VariacaoServicoResponse criar(Long servicoId, VariacaoServicoRequest request) {
        Servico servico = buscarServico(servicoId);
        exigirFilialAtiva(servico);
        String nome = NomeDoCatalogo.normalizar(request.nome());
        garantirNomeUnico(servicoId, nome, null);

        VariacaoServico variacao = new VariacaoServico(servico, nome, request.preco(), request.duracaoMinutos());
        aplicar(variacao, nome, request);
        return VariacaoServicoResponse.from(variacoes.save(variacao));
    }

    @Transactional
    public VariacaoServicoResponse atualizar(Long id, VariacaoServicoRequest request) {
        VariacaoServico variacao = buscarEntidade(id);
        exigirFilialAtiva(variacao.getServico());
        String nome = NomeDoCatalogo.normalizar(request.nome());
        garantirNomeUnico(variacao.getServico().getId(), nome, id);

        aplicar(variacao, nome, request);
        return VariacaoServicoResponse.from(variacoes.save(variacao));
    }

    @Transactional
    public VariacaoServicoResponse alterarAtiva(Long id, boolean ativa) {
        VariacaoServico variacao = buscarEntidade(id);
        exigirFilialAtiva(variacao.getServico());
        variacao.setAtiva(ativa);
        return VariacaoServicoResponse.from(variacoes.save(variacao));
    }

    /** Todas as variacoes, ativas e inativas, para o administrador. */
    @Transactional(readOnly = true)
    public List<VariacaoServicoResponse> listarTodas(Long servicoId) {
        buscarServico(servicoId);
        return variacoes.findByServicoIdOrderByOrdemAscNomeAscIdAsc(servicoId).stream()
                .map(VariacaoServicoResponse::from)
                .toList();
    }

    /**
     * Variacoes que o cliente pode escolher. Um servico que nao e agendavel
     * responde 404, como na consulta publica do servico.
     */
    @Transactional(readOnly = true)
    public List<VariacaoServicoResponse> listarPublicas(Long servicoId) {
        if (!buscarServico(servicoId).isAgendavel()) {
            throw new RecursoNaoEncontradoException("servico nao encontrado");
        }
        return variacoes.findByServicoIdAndAtivaTrueOrderByOrdemAscNomeAscIdAsc(servicoId).stream()
                .map(VariacaoServicoResponse::from)
                .toList();
    }

    /** Filial do servico, para o controller conferir a permissao. */
    @Transactional(readOnly = true)
    public Long unidadeDoServico(Long servicoId) {
        return buscarServico(servicoId).getUnidade().getId();
    }

    /** Filial dona da variacao, para o controller conferir a permissao. */
    @Transactional(readOnly = true)
    public Long unidadeDa(Long id) {
        return buscarEntidade(id).getServico().getUnidade().getId();
    }

    private void aplicar(VariacaoServico variacao, String nome, VariacaoServicoRequest request) {
        variacao.atualizar(nome, NomeDoCatalogo.descricao(request.descricao()), request.preco(),
                request.duracaoMinutos(), request.intervaloMinutos(), NomeDoCatalogo.ordem(request.ordem()));
    }

    private void garantirNomeUnico(Long servicoId, String nome, Long idIgnorado) {
        boolean repetido = idIgnorado == null
                ? variacoes.existsByServicoIdAndNomeIgnoreCase(servicoId, nome)
                : variacoes.existsByServicoIdAndNomeIgnoreCaseAndIdNot(servicoId, nome, idIgnorado);
        if (repetido) {
            throw new ConflitoException("ja existe uma variacao com o nome '" + nome + "' neste servico");
        }
    }

    private void exigirFilialAtiva(Servico servico) {
        if (!servico.getUnidade().isAtiva()) {
            throw new AccessDeniedException("filial inativa");
        }
    }

    private Servico buscarServico(Long servicoId) {
        return servicos.findById(servicoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("servico " + servicoId + " nao encontrado"));
    }

    private VariacaoServico buscarEntidade(Long id) {
        return variacoes.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("variacao " + id + " nao encontrada"));
    }
}
