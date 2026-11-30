package br.ufpa.dsai.estilomarcado.fidelidade;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;
import br.ufpa.dsai.estilomarcado.fidelidade.SimulacaoDePontos.Pedido;
import br.ufpa.dsai.estilomarcado.fidelidade.SimulacaoDePontos.Resultado;

/**
 * Quantos pontos um atendimento realizado valeria, pela versao vigente num
 * instante ou por uma proposta ainda nao publicada. Nao grava nada.
 */
@Service
public class SimulacaoService {

    static final BigDecimal MAIOR_PRECO = new BigDecimal("9999999999.99");

    private final AcessoAoPrograma acesso;
    private final CatalogoDoPrograma catalogo;
    private final VersaoDeRegraRepository versoes;
    private final Clock clock;

    public SimulacaoService(AcessoAoPrograma acesso, CatalogoDoPrograma catalogo, VersaoDeRegraRepository versoes,
                            Clock clock) {
        this.acesso = acesso;
        this.catalogo = catalogo;
        this.versoes = versoes;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Resultado simular(Long estabelecimentoId, Pedido pedido) {
        acesso.exigirEquipe(estabelecimentoId);
        if (pedido == null || pedido.servicoId() == null) {
            throw new IllegalArgumentException("servicoId obrigatorio");
        }
        validarPreco(pedido.preco());
        catalogo.alvo(estabelecimentoId, pedido.servicoId(), pedido.variacaoId());
        Servico servico = catalogo.servico(estabelecimentoId, pedido.servicoId());
        Instant instante = pedido.instante() == null ? clock.instant() : pedido.instante();
        CalculoDePontos.Atendido atendido = new CalculoDePontos.Atendido(true, pedido.servicoId(),
                pedido.variacaoId(), servico.getCategoria() == null ? null : servico.getCategoria().getId(),
                pedido.preco());

        if (pedido.proposta() != null) {
            RegraDeFidelidade regra = ValidacaoDaProposta.regra(pedido.proposta());
            regra.bonus().forEach(bonus -> catalogo.alvo(estabelecimentoId, bonus));
            return Resultado.de(true, null, instante, CalculoDePontos.calcular(regra, atendido));
        }
        Optional<VersaoDeRegra> versao = versoes.vigenteEm(estabelecimentoId, instante);
        return Resultado.de(false, versao.map(VersaoDeRegra::getNumero).orElse(null), instante,
                CalculoDePontos.calcular(versao.map(VersaoDeRegra::regra).orElse(null), atendido));
    }

    static void validarPreco(BigDecimal preco) {
        if (preco == null || preco.signum() < 0 || preco.scale() > 2 || preco.compareTo(MAIOR_PRECO) > 0) {
            throw new IllegalArgumentException("preco obrigatorio, de 0 a 9.999.999.999,99, com ate 2 casas");
        }
    }
}
