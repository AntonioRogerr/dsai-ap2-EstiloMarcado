package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.agendamento.AgendamentoConflitoException;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo;

/**
 * Unico caminho que muda uma carteira. Trava a linha da carteira, confere o
 * saldo, grava o lancamento e acerta os lotes:
 * <ul>
 * <li>credito cobre primeiro o saldo negativo e abre lote com o que sobra;</li>
 * <li>debito nunca deixa o saldo negativo e consome os lotes na ordem de
 * vencimento;</li>
 * <li>estorno consome o lote do proprio credito e depois os outros; o que
 * faltar fica como saldo negativo;</li>
 * <li>expiracao zera o lote vencido.</li>
 * </ul>
 * Assim, a soma do restante dos lotes e sempre o saldo, quando positivo.
 */
@Service
public class MovimentacaoDePontos {

    private final CarteiraDePontosRepository carteiras;
    private final LancamentoDePontosRepository lancamentos;
    private final LoteDePontosRepository lotes;
    private final ValidadeDosPontosRepository validades;
    private final Clock clock;

    public MovimentacaoDePontos(CarteiraDePontosRepository carteiras, LancamentoDePontosRepository lancamentos,
                                LoteDePontosRepository lotes, ValidadeDosPontosRepository validades, Clock clock) {
        this.carteiras = carteiras;
        this.lancamentos = lancamentos;
        this.lotes = lotes;
        this.validades = validades;
        this.clock = clock;
    }

    /**
     * Trava a carteira do cliente no estabelecimento, criando-a se preciso.
     * Quem vai decidir o movimento olhando o estado (credito ativo, lote
     * vencido) trava antes de olhar.
     */
    @Transactional
    public CarteiraDePontos travar(Long clienteId, Long estabelecimentoId) {
        carteiras.garantir(clienteId, estabelecimentoId, clock.instant());
        return carteiras.travar(clienteId, estabelecimentoId).orElseThrow();
    }

    /** Lanca o movimento na carteira do cliente no estabelecimento. */
    @Transactional
    public LancamentoDePontos lancar(Long clienteId, Long estabelecimentoId, Movimento movimento) {
        return lancar(travar(clienteId, estabelecimentoId), movimento);
    }

    /** Lanca o movimento numa carteira ja travada nesta transacao. */
    @Transactional
    public LancamentoDePontos lancar(CarteiraDePontos carteira, Movimento movimento) {
        if (movimento.tipo() == Tipo.DEBITO && carteira.getSaldo() < movimento.pontos()) {
            throw new AgendamentoConflitoException("SALDO_INSUFICIENTE",
                    "saldo de " + carteira.getSaldo() + " pontos nao cobre " + movimento.pontos());
        }
        Instant agora = clock.instant();
        long deficitAntes = carteira.deficit();
        long saldo = carteira.aplicar(movimento.tipo().sinal() * movimento.pontos(), agora);
        LancamentoDePontos lancamento = lancamentos.save(new LancamentoDePontos(carteira, movimento, saldo, agora));
        switch (movimento.tipo()) {
            case CREDITO -> abrirLote(carteira, lancamento, movimento.pontos() - deficitAntes, agora);
            case DEBITO -> consumir(lotes.naOrdemDeConsumo(carteira.getId()), movimento.pontos());
            case ESTORNO -> consumir(ordemDoEstorno(carteira, movimento.estorna()), movimento.pontos());
            case EXPIRACAO -> movimento.lote().consumir(movimento.pontos());
        }
        return lancamento;
    }

    private void abrirLote(CarteiraDePontos carteira, LancamentoDePontos credito, long pontos, Instant agora) {
        if (pontos > 0) {
            Integer dias = validades.diasDe(carteira.getEstabelecimento().getId());
            lotes.save(new LoteDePontos(carteira, credito, pontos, ValidadeDosPontos.vencimento(dias, agora)));
        }
    }

    /** O lote do credito estornado primeiro, depois os outros na ordem de consumo. */
    private List<LoteDePontos> ordemDoEstorno(CarteiraDePontos carteira, LancamentoDePontos credito) {
        List<LoteDePontos> ordem = new ArrayList<>();
        lotes.findByCreditoId(credito.getId()).ifPresent(ordem::add);
        lotes.naOrdemDeConsumo(carteira.getId()).stream()
                .filter(lote -> !ordem.contains(lote))
                .forEach(ordem::add);
        return ordem;
    }

    /** Tira os pontos dos lotes na ordem dada e devolve o que nao coube. */
    static long consumir(List<LoteDePontos> ordem, long pontos) {
        long falta = pontos;
        for (LoteDePontos lote : ordem) {
            if (falta == 0) {
                break;
            }
            falta -= lote.consumir(falta);
        }
        return falta;
    }
}
