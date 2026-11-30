package br.ufpa.dsai.estilomarcado.fidelidade;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import br.ufpa.dsai.estilomarcado.autenticacao.model.PerfilUsuario;
import br.ufpa.dsai.estilomarcado.autenticacao.security.UsuarioAtual;
import br.ufpa.dsai.estilomarcado.autenticacao.security.UsuarioPrincipal;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RecursoNaoEncontradoException;
import br.ufpa.dsai.estilomarcado.catalogo.model.Unidade;
import br.ufpa.dsai.estilomarcado.catalogo.repository.UnidadeRepository;

/**
 * Quem mexe no programa de fidelidade de um estabelecimento. Estabelecimento
 * de outra equipe responde como inexistente; perfil sem permissao, 403.
 */
@Component
public class AcessoAoPrograma {

    private final UsuarioAtual atual;
    private final UnidadeRepository unidades;

    public AcessoAoPrograma(UsuarioAtual atual, UnidadeRepository unidades) {
        this.atual = atual;
        this.unidades = unidades;
    }

    /** Publica e cancela versoes: so o administrador da filial principal, ativa, do estabelecimento. */
    public UsuarioPrincipal exigirGestor(Long estabelecimentoId) {
        UsuarioPrincipal sessao = atual.get();
        if (sessao.perfil() != PerfilUsuario.ADMINISTRADOR) {
            throw new AccessDeniedException("acesso negado");
        }
        Unidade propria = unidadeDoEstabelecimento(sessao, estabelecimentoId);
        if (!propria.isPrincipal() || !propria.isAtiva()) {
            throw new AccessDeniedException("so o administrador da filial principal altera o programa");
        }
        return sessao;
    }

    /** Consulta o historico e simula: administrador ou recepcao de qualquer filial do estabelecimento. */
    public UsuarioPrincipal exigirEquipe(Long estabelecimentoId) {
        UsuarioPrincipal sessao = atual.get();
        if (sessao.perfil() != PerfilUsuario.ADMINISTRADOR && sessao.perfil() != PerfilUsuario.RECEPCAO) {
            throw new AccessDeniedException("acesso negado");
        }
        unidadeDoEstabelecimento(sessao, estabelecimentoId);
        return sessao;
    }

    /** Filial da sessao, desde que seja do estabelecimento pedido. */
    private Unidade unidadeDoEstabelecimento(UsuarioPrincipal sessao, Long estabelecimentoId) {
        if (sessao.unidadeId() == null) {
            throw new RecursoNaoEncontradoException("estabelecimento nao encontrado");
        }
        return unidades.findById(sessao.unidadeId())
                .filter(unidade -> unidade.getEstabelecimento().getId().equals(estabelecimentoId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("estabelecimento nao encontrado"));
    }
}
