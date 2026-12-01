package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.agendamento.model.Cliente;
import br.ufpa.dsai.estilomarcado.agendamento.repository.ClienteRepository;
import br.ufpa.dsai.estilomarcado.autenticacao.repository.UsuarioRepository;
import br.ufpa.dsai.estilomarcado.autenticacao.security.UsuarioPrincipal;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RecursoNaoEncontradoException;
import br.ufpa.dsai.estilomarcado.catalogo.model.Estabelecimento;
import br.ufpa.dsai.estilomarcado.fidelidade.AcessoAoPrograma;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo;
import jakarta.persistence.EntityManager;

/**
 * Carteiras do estabelecimento para a equipe: consulta pela recepcao e pelo
 * administrador de qualquer filial, ajuste manual so pelo gestor do programa.
 */
@Service
public class CarteirasDaEquipeService {

    public static final int BUSCA_MAXIMA = 120;
    public static final int MOTIVO_MINIMO = 3;
    public static final int MOTIVO_MAXIMO = 500;

    /** Corpo do ajuste manual. */
    public record PedidoDeAjuste(Tipo tipo, Long pontos, String motivo) {}

    private final AcessoAoPrograma acesso;
    private final CarteiraDePontosRepository carteiras;
    private final ClienteRepository clientes;
    private final LoteDePontosRepository lotes;
    private final UsuarioRepository usuarios;
    private final MovimentacaoDePontos movimentacao;
    private final ConsultaDeCarteiras consulta;
    private final EntityManager entityManager;

    public CarteirasDaEquipeService(AcessoAoPrograma acesso, CarteiraDePontosRepository carteiras,
                                    ClienteRepository clientes, LoteDePontosRepository lotes,
                                    UsuarioRepository usuarios, MovimentacaoDePontos movimentacao,
                                    ConsultaDeCarteiras consulta, EntityManager entityManager) {
        this.acesso = acesso;
        this.carteiras = carteiras;
        this.clientes = clientes;
        this.lotes = lotes;
        this.usuarios = usuarios;
        this.movimentacao = movimentacao;
        this.consulta = consulta;
        this.entityManager = entityManager;
    }

    /** Carteiras do estabelecimento pelo nome do cliente; a busca e por parte do nome, sem caixa. */
    @Transactional(readOnly = true)
    public ExtratoDePontos.Carteiras listar(Long estabelecimentoId, String busca, Integer pagina, Integer tamanho) {
        acesso.exigirEquipe(estabelecimentoId);
        String termo = busca == null ? "" : busca.strip();
        if (termo.length() > BUSCA_MAXIMA) {
            throw new IllegalArgumentException("busca deve ter no maximo " + BUSCA_MAXIMA + " caracteres");
        }
        Page<CarteiraDePontos> pagos = carteiras.doEstabelecimento(estabelecimentoId, termo,
                ConsultaDeCarteiras.pagina(pagina, tamanho));
        return new ExtratoDePontos.Carteiras(pagos.stream().map(consulta::resumo).toList(), pagos.getNumber(),
                pagos.getSize(), pagos.getTotalElements(), pagos.getTotalPages());
    }

    /** Situacao da carteira de um cliente atendido no estabelecimento. */
    @Transactional(readOnly = true)
    public ExtratoDePontos.Carteira carteira(Long estabelecimentoId, Long clienteId) {
        acesso.exigirEquipe(estabelecimentoId);
        Cliente cliente = clienteAlcancavel(estabelecimentoId, clienteId);
        return carteiras.findByClienteIdAndEstabelecimentoId(clienteId, estabelecimentoId)
                .map(consulta::resumo)
                .orElseGet(() -> ConsultaDeCarteiras.vazia(estabelecimento(estabelecimentoId), cliente));
    }

    /** Extrato do cliente com o autor de cada ajuste. */
    @Transactional(readOnly = true)
    public ExtratoDePontos.Pagina extrato(Long estabelecimentoId, Long clienteId, Integer pagina, Integer tamanho,
                                          Tipo tipo) {
        acesso.exigirEquipe(estabelecimentoId);
        var paginacao = ConsultaDeCarteiras.pagina(pagina, tamanho);
        Cliente cliente = clienteAlcancavel(estabelecimentoId, clienteId);
        CarteiraDePontos carteira = carteiras.findByClienteIdAndEstabelecimentoId(clienteId, estabelecimentoId)
                .orElse(null);
        return consulta.extrato(carteira, ConsultaDeCarteiras.vazia(estabelecimento(estabelecimentoId), cliente),
                paginacao, tipo, true);
    }

    /** Credito ou debito manual pelo gestor do programa, com motivo. */
    @Transactional
    public ExtratoDePontos.Item ajustar(Long estabelecimentoId, Long clienteId, PedidoDeAjuste pedido) {
        UsuarioPrincipal sessao = acesso.exigirGestor(estabelecimentoId);
        Movimento ajuste = Movimento.ajuste(tipoDoAjuste(pedido.tipo()), pontosDoAjuste(pedido.pontos()),
                usuarios.getReferenceById(sessao.id()), motivoDoAjuste(pedido.motivo()));
        clienteAlcancavel(estabelecimentoId, clienteId);
        LancamentoDePontos lancamento = movimentacao.lancar(clienteId, estabelecimentoId, ajuste);
        return ConsultaDeCarteiras.item(lancamento, lotes.findByCreditoId(lancamento.getId()).orElse(null), true);
    }

    static Tipo tipoDoAjuste(Tipo tipo) {
        if (tipo != Tipo.CREDITO && tipo != Tipo.DEBITO) {
            throw new IllegalArgumentException("tipo do ajuste deve ser CREDITO ou DEBITO");
        }
        return tipo;
    }

    static long pontosDoAjuste(Long pontos) {
        if (pontos == null || pontos < 1 || pontos > Movimento.PONTOS_MAXIMOS) {
            throw new IllegalArgumentException("pontos do ajuste devem ficar entre 1 e " + Movimento.PONTOS_MAXIMOS);
        }
        return pontos;
    }

    static String motivoDoAjuste(String motivo) {
        String limpo = motivo == null ? "" : motivo.strip();
        if (limpo.length() < MOTIVO_MINIMO || limpo.length() > MOTIVO_MAXIMO) {
            throw new IllegalArgumentException(
                    "motivo do ajuste deve ter entre " + MOTIVO_MINIMO + " e " + MOTIVO_MAXIMO + " caracteres");
        }
        return limpo;
    }

    /** Cliente com carteira ou atendimento no estabelecimento; os outros respondem 404. */
    private Cliente clienteAlcancavel(Long estabelecimentoId, Long clienteId) {
        boolean alcancavel = carteiras.findByClienteIdAndEstabelecimentoId(clienteId, estabelecimentoId).isPresent()
                || carteiras.clienteAtendidoNoEstabelecimento(clienteId, estabelecimentoId);
        return clientes.findById(clienteId).filter(cliente -> alcancavel)
                .orElseThrow(() -> new RecursoNaoEncontradoException("cliente nao encontrado"));
    }

    private Estabelecimento estabelecimento(Long estabelecimentoId) {
        return entityManager.find(Estabelecimento.class, estabelecimentoId);
    }
}
