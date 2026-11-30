package br.ufpa.dsai.estilomarcado.catalogo.condicao;

import java.time.Clock;
import java.util.Comparator;
import java.util.List;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RecursoNaoEncontradoException;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RegraDeNegocioException;
import br.ufpa.dsai.estilomarcado.catalogo.model.Profissional;
import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;
import br.ufpa.dsai.estilomarcado.catalogo.repository.ProfissionalRepository;
import br.ufpa.dsai.estilomarcado.catalogo.repository.ServicoRepository;

/**
 * Cadastro das condicoes por profissional. A permissao do administrador da
 * filial e conferida no controller. Mudar as condicoes trava o profissional,
 * na mesma ordem que a agenda usa, para uma reserva simultanea ver ou o valor
 * antigo ou o novo, nunca uma mistura.
 */
@Service
public class CondicaoProfissionalService {

    private final CondicaoProfissionalServicoRepository condicoes;
    private final ServicoRepository servicos;
    private final ProfissionalRepository profissionais;
    private final Clock clock;

    public CondicaoProfissionalService(CondicaoProfissionalServicoRepository condicoes, ServicoRepository servicos,
                                       ProfissionalRepository profissionais, Clock clock) {
        this.condicoes = condicoes;
        this.servicos = servicos;
        this.profissionais = profissionais;
        this.clock = clock;
    }

    /** Condicoes de cada profissional habilitado, em ordem de nome. */
    @Transactional(readOnly = true)
    public List<CondicaoProfissionalResponse> listar(Long servicoId) {
        Servico servico = buscarServico(servicoId);
        return servico.getProfissionais().stream()
                .sorted(Comparator.comparing(Profissional::getNome).thenComparing(Profissional::getId))
                .map(profissional -> resposta(servico, profissional,
                        condicoes.findById(chave(servico, profissional)).orElse(null)))
                .toList();
    }

    /** Grava as condicoes proprias; sem nenhum campo, volta ao padrao do servico. */
    @Transactional
    public CondicaoProfissionalResponse definir(Long servicoId, Long profissionalId,
                                                CondicaoProfissionalRequest request) {
        Servico servico = buscarServico(servicoId);
        Profissional profissional = travarHabilitado(servico, profissionalId);
        if (request.vazia()) {
            condicoes.findById(chave(servico, profissional)).ifPresent(condicoes::delete);
            return resposta(servico, profissional, null);
        }
        CondicaoProfissionalServico condicao = condicoes.findById(chave(servico, profissional))
                .orElseGet(() -> new CondicaoProfissionalServico(servico.getId(), profissional.getId()));
        condicao.definir(request.preco(), request.duracaoMinutos(), request.intervaloMinutos(), clock.instant());
        return resposta(servico, profissional, condicoes.save(condicao));
    }

    /** Volta o profissional ao preco, a duracao e ao intervalo do servico. */
    @Transactional
    public void remover(Long servicoId, Long profissionalId) {
        Servico servico = buscarServico(servicoId);
        Profissional profissional = travarHabilitado(servico, profissionalId);
        condicoes.findById(chave(servico, profissional)).ifPresent(condicoes::delete);
    }

    /** Filial do servico, para o controller conferir a permissao. */
    @Transactional(readOnly = true)
    public Long unidadeDoServico(Long servicoId) {
        return buscarServico(servicoId).getUnidade().getId();
    }

    private Profissional travarHabilitado(Servico servico, Long profissionalId) {
        if (!servico.getUnidade().isAtiva()) {
            throw new AccessDeniedException("filial inativa");
        }
        boolean habilitado = servico.getProfissionais().stream()
                .anyMatch(profissional -> profissional.getId().equals(profissionalId));
        if (!habilitado) {
            throw new RegraDeNegocioException("o profissional precisa estar habilitado no servico");
        }
        return profissionais.bloquear(profissionalId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("profissional nao encontrado"));
    }

    private Servico buscarServico(Long servicoId) {
        return servicos.findById(servicoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("servico " + servicoId + " nao encontrado"));
    }

    private static CondicaoProfissionalServico.Chave chave(Servico servico, Profissional profissional) {
        return new CondicaoProfissionalServico.Chave(servico.getId(), profissional.getId());
    }

    private static CondicaoProfissionalResponse resposta(Servico servico, Profissional profissional,
                                                         CondicaoProfissionalServico condicao) {
        CondicoesEfetivas efetivas = CondicoesEfetivas.combinar(servico, condicao);
        return new CondicaoProfissionalResponse(profissional.getId(), profissional.getNome(), profissional.isAtivo(),
                efetivas.preco(), efetivas.duracaoMinutos(), efetivas.intervaloMinutos(),
                condicao == null ? null : condicao.getPreco(),
                condicao == null ? null : condicao.getDuracaoMinutos(),
                condicao == null ? null : condicao.getIntervaloMinutos(),
                efetivas.proprias());
    }
}
