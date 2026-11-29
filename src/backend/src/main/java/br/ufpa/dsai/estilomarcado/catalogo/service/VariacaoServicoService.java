package br.ufpa.dsai.estilomarcado.catalogo.service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.catalogo.api.dto.CapaResponse;
import br.ufpa.dsai.estilomarcado.catalogo.api.dto.VariacaoServicoRequest;
import br.ufpa.dsai.estilomarcado.catalogo.api.dto.VariacaoServicoResponse;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.ConflitoException;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RecursoNaoEncontradoException;
import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;
import br.ufpa.dsai.estilomarcado.catalogo.model.VariacaoServico;
import br.ufpa.dsai.estilomarcado.catalogo.repository.ServicoRepository;
import br.ufpa.dsai.estilomarcado.catalogo.repository.VariacaoServicoRepository;
import br.ufpa.dsai.estilomarcado.catalogo.foto.FotoVariacaoRepository;

/**
 * Variacoes de um servico (degrade, social, infantil...). A permissao do
 * administrador da filial e conferida no controller.
 */
@Service
public class VariacaoServicoService {

    private final VariacaoServicoRepository variacoes;
    private final ServicoRepository servicos;
    private final FotoVariacaoRepository fotos;

    public VariacaoServicoService(VariacaoServicoRepository variacoes, ServicoRepository servicos,
                                  FotoVariacaoRepository fotos) {
        this.variacoes = variacoes;
        this.servicos = servicos;
        this.fotos = fotos;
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
        return comCapas(variacoes.findByServicoIdOrderByOrdemAscNomeAscIdAsc(servicoId));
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
        return comCapas(variacoes.findByServicoIdAndAtivaTrueOrderByOrdemAscNomeAscIdAsc(servicoId));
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
        variacao.recomendar(NomeDoCatalogo.descricao(request.indicadoPara()),
                NomeDoCatalogo.descricao(request.manutencao()));
    }

    /** Monta as respostas com a capa de cada variacao, buscando as capas numa consulta so. */
    private List<VariacaoServicoResponse> comCapas(List<VariacaoServico> lista) {
        Map<Long, CapaResponse> capas = fotos.findByVariacaoIdInAndCapaTrue(
                        lista.stream().map(VariacaoServico::getId).toList()).stream()
                .collect(Collectors.toMap(foto -> foto.getVariacao().getId(),
                        foto -> CapaResponse.daFoto(foto.getId(), foto.getTextoAlternativo())));
        return lista.stream()
                .map(variacao -> VariacaoServicoResponse.from(variacao, capas.get(variacao.getId())))
                .toList();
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
