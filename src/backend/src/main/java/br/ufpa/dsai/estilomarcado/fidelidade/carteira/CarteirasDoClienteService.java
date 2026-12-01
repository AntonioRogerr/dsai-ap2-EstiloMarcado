package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.util.List;
import java.util.Optional;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.agendamento.model.Cliente;
import br.ufpa.dsai.estilomarcado.agendamento.repository.ClienteRepository;
import br.ufpa.dsai.estilomarcado.autenticacao.model.PerfilUsuario;
import br.ufpa.dsai.estilomarcado.autenticacao.security.UsuarioAtual;
import br.ufpa.dsai.estilomarcado.autenticacao.security.UsuarioPrincipal;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RecursoNaoEncontradoException;
import br.ufpa.dsai.estilomarcado.catalogo.model.Estabelecimento;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo;
import jakarta.persistence.EntityManager;

/** Carteiras e extratos do cliente com sessao. Sem autor nos lancamentos. */
@Service
public class CarteirasDoClienteService {

    private final UsuarioAtual atual;
    private final ClienteRepository clientes;
    private final CarteiraDePontosRepository carteiras;
    private final ConsultaDeCarteiras consulta;
    private final EntityManager entityManager;

    public CarteirasDoClienteService(UsuarioAtual atual, ClienteRepository clientes,
                                     CarteiraDePontosRepository carteiras, ConsultaDeCarteiras consulta,
                                     EntityManager entityManager) {
        this.atual = atual;
        this.clientes = clientes;
        this.carteiras = carteiras;
        this.consulta = consulta;
        this.entityManager = entityManager;
    }

    /** Carteiras do cliente, pelo nome do estabelecimento. Quem nunca pontuou recebe a lista vazia. */
    @Transactional(readOnly = true)
    public List<ExtratoDePontos.Carteira> minhas() {
        return clienteDaSessao()
                .map(cliente -> carteiras.doCliente(cliente.getId()).stream().map(consulta::resumo).toList())
                .orElse(List.of());
    }

    /** Extrato do cliente num estabelecimento; sem carteira, a pagina vem vazia com saldo zero. */
    @Transactional(readOnly = true)
    public ExtratoDePontos.Pagina extrato(Long estabelecimentoId, Integer pagina, Integer tamanho, Tipo tipo) {
        var paginacao = ConsultaDeCarteiras.pagina(pagina, tamanho);
        Optional<Cliente> cliente = clienteDaSessao();
        Estabelecimento estabelecimento = entityManager.find(Estabelecimento.class, estabelecimentoId);
        if (estabelecimento == null) {
            throw new RecursoNaoEncontradoException("estabelecimento nao encontrado");
        }
        CarteiraDePontos carteira = cliente
                .flatMap(c -> carteiras.findByClienteIdAndEstabelecimentoId(c.getId(), estabelecimentoId))
                .orElse(null);
        ExtratoDePontos.Carteira semCarteira = cliente.map(c -> ConsultaDeCarteiras.vazia(estabelecimento, c))
                .orElseGet(() -> new ExtratoDePontos.Carteira(estabelecimento.getId(), estabelecimento.getNome(),
                        null, null, 0, 0, null, null));
        return consulta.extrato(carteira, semCarteira, paginacao, tipo, false);
    }

    /** O cliente da conta da sessao, se ja existe; outros perfis recebem 403. */
    private Optional<Cliente> clienteDaSessao() {
        UsuarioPrincipal sessao = atual.get();
        if (sessao.perfil() != PerfilUsuario.CLIENTE) {
            throw new AccessDeniedException("so o cliente consulta as proprias carteiras");
        }
        return clientes.findByUsuarioId(sessao.id());
    }
}
