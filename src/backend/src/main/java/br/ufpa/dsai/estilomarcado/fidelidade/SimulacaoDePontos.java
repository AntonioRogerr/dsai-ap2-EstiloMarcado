package br.ufpa.dsai.estilomarcado.fidelidade;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import br.ufpa.dsai.estilomarcado.fidelidade.PontosCalculados.Linha;
import br.ufpa.dsai.estilomarcado.fidelidade.PontosCalculados.Motivo;

/** Pedido e resultado da simulacao de um atendimento realizado. */
public final class SimulacaoDePontos {

    private SimulacaoDePontos() {
    }

    /**
     * Atendimento hipotetico. Sem {@code instante}, agora; com
     * {@code proposta}, calcula por ela em vez da versao vigente.
     */
    public record Pedido(Long servicoId, Long variacaoId, BigDecimal preco, Instant instante,
                         PropostaDeRegra proposta) {}

    /**
     * @param versao numero da versao vigente usada; nulo na proposta ou sem versao
     */
    public record Resultado(boolean proposta, Integer versao, Instant instante, Motivo motivo, long total,
                            long bruto, boolean tetoAplicado, List<Linha> linhas) {

        static Resultado de(boolean proposta, Integer versao, Instant instante, PontosCalculados pontos) {
            return new Resultado(proposta, versao, instante, pontos.motivo(), pontos.total(), pontos.bruto(),
                    pontos.tetoAplicado(), pontos.linhas());
        }
    }
}
