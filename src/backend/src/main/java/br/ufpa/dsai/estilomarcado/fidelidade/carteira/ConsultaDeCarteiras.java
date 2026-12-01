package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import br.ufpa.dsai.estilomarcado.agendamento.model.Cliente;
import br.ufpa.dsai.estilomarcado.catalogo.model.Estabelecimento;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo;

/**
 * Monta as respostas de carteira e extrato para o cliente e para a equipe.
 * Nao confere permissao: quem chama ja conferiu.
 */
@Component
public class ConsultaDeCarteiras {

    public static final int TAMANHO_PADRAO = 20;
    public static final int TAMANHO_MAXIMO = 100;

    private final LancamentoDePontosRepository lancamentos;
    private final LoteDePontosRepository lotes;
    private final Clock clock;

    public ConsultaDeCarteiras(LancamentoDePontosRepository lancamentos, LoteDePontosRepository lotes,
                               Clock clock) {
        this.lancamentos = lancamentos;
        this.lotes = lotes;
        this.clock = clock;
    }

    /** Pagina pedida, conferindo os limites. Nulos valem a primeira pagina e o tamanho padrao. */
    public static Pageable pagina(Integer pagina, Integer tamanho) {
        int numero = pagina == null ? 0 : pagina;
        int itens = tamanho == null ? TAMANHO_PADRAO : tamanho;
        if (numero < 0) {
            throw new IllegalArgumentException("pagina deve ser 0 ou mais");
        }
        if (itens < 1 || itens > TAMANHO_MAXIMO) {
            throw new IllegalArgumentException("tamanho deve ficar entre 1 e " + TAMANHO_MAXIMO);
        }
        return PageRequest.of(numero, itens);
    }

    /** Situacao da carteira gravada. */
    public ExtratoDePontos.Carteira resumo(CarteiraDePontos carteira) {
        Instant aviso = clock.instant().plus(Duration.ofDays(ExtratoDePontos.DIAS_DO_AVISO));
        return new ExtratoDePontos.Carteira(carteira.getEstabelecimento().getId(),
                carteira.getEstabelecimento().getNome(), carteira.getCliente().getId(),
                carteira.getCliente().getNome(), carteira.getSaldo(),
                lotes.vencendoAte(carteira.getId(), aviso),
                lotes.proximoVencimento(carteira.getId()).orElse(null), carteira.getAtualizadaEm());
    }

    /** Situacao de quem ainda nao tem carteira: saldo zero. */
    public static ExtratoDePontos.Carteira vazia(Estabelecimento estabelecimento, Cliente cliente) {
        return new ExtratoDePontos.Carteira(estabelecimento.getId(), estabelecimento.getNome(), cliente.getId(),
                cliente.getNome(), 0, 0, null, null);
    }

    /**
     * Pagina do extrato. Sem carteira, a pagina vem vazia com o resumo
     * {@code semCarteira}.
     *
     * @param comAutor verdadeiro so para a equipe
     */
    public ExtratoDePontos.Pagina extrato(CarteiraDePontos carteira, ExtratoDePontos.Carteira semCarteira,
                                          Pageable pagina, Tipo tipo, boolean comAutor) {
        if (carteira == null) {
            return new ExtratoDePontos.Pagina(semCarteira, List.of(), pagina.getPageNumber(), pagina.getPageSize(),
                    0, 0);
        }
        Page<LancamentoDePontos> pagos = lancamentos.extrato(carteira.getId(), tipo, pagina);
        List<Long> creditos = pagos.stream().filter(l -> l.getTipo() == Tipo.CREDITO)
                .map(LancamentoDePontos::getId).toList();
        Map<Long, LoteDePontos> lotesDosCreditos = creditos.isEmpty() ? Map.of()
                : lotes.findByCreditoIdIn(creditos).stream()
                        .collect(Collectors.toMap(lote -> lote.getCredito().getId(), Function.identity()));
        List<ExtratoDePontos.Item> itens = pagos.stream()
                .map(lancamento -> item(lancamento, lotesDosCreditos.get(lancamento.getId()), comAutor))
                .toList();
        return new ExtratoDePontos.Pagina(resumo(carteira), itens, pagos.getNumber(), pagos.getSize(),
                pagos.getTotalElements(), pagos.getTotalPages());
    }

    /** Um lancamento como item do extrato. */
    public static ExtratoDePontos.Item item(LancamentoDePontos lancamento, LoteDePontos lote, boolean comAutor) {
        var atendimento = lancamento.getAtendimento();
        return new ExtratoDePontos.Item(lancamento.getId(), lancamento.getTipo(), lancamento.getOrigem(),
                lancamento.getPontos(), lancamento.getSaldoApos(), lancamento.getOcorridoEm(),
                lancamento.getMotivo(), lote == null ? null : lote.getVenceEm(),
                atendimento == null ? null
                        : new ExtratoDePontos.Atendimento(atendimento.getId(), atendimento.getServicoNome(),
                                atendimento.inicioNoTempo()),
                lancamento.getVersaoRegra() == null ? null : lancamento.getVersaoRegra().getNumero(),
                comAutor && lancamento.getAutor() != null ? lancamento.getAutor().getNome() : null);
    }
}
