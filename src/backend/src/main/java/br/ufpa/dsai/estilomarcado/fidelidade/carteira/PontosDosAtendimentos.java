package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.agendamento.model.Atendimento;
import br.ufpa.dsai.estilomarcado.agendamento.model.AtendimentoStatus;
import br.ufpa.dsai.estilomarcado.agendamento.repository.AtendimentoRepository;
import br.ufpa.dsai.estilomarcado.fidelidade.PontosDoAtendimento;
import br.ufpa.dsai.estilomarcado.fidelidade.PontosDoAtendimentoService;
import br.ufpa.dsai.estilomarcado.fidelidade.VersaoDeRegra;
import br.ufpa.dsai.estilomarcado.fidelidade.VersaoDeRegraRepository;

/**
 * Mantem a carteira de acordo com o estado atual de cada atendimento:
 * realizado tem um credito ativo, os outros estados nao tem nenhum. Olhar o
 * estado, e nao o tipo do evento, deixa a sincronizacao idempotente: evento
 * repetido, fora de ordem ou reprocessado chega sempre ao mesmo resultado.
 */
@Service
public class PontosDosAtendimentos {

    /** O que a sincronizacao fez com a carteira. */
    public enum Resultado { CREDITADO, ESTORNADO, SEM_MUDANCA, SEM_PONTOS }

    private final AtendimentoRepository atendimentos;
    private final LancamentoDePontosRepository lancamentos;
    private final MovimentacaoDePontos movimentacao;
    private final PontosDoAtendimentoService calculo;
    private final VersaoDeRegraRepository versoes;

    public PontosDosAtendimentos(AtendimentoRepository atendimentos, LancamentoDePontosRepository lancamentos,
                                 MovimentacaoDePontos movimentacao, PontosDoAtendimentoService calculo,
                                 VersaoDeRegraRepository versoes) {
        this.atendimentos = atendimentos;
        this.lancamentos = lancamentos;
        this.movimentacao = movimentacao;
        this.calculo = calculo;
        this.versoes = versoes;
    }

    /**
     * Sincroniza o atendimento numa transacao propria. A linha do atendimento
     * fica travada ate o fim, entao duas sincronizacoes do mesmo atendimento
     * nunca decidem ao mesmo tempo.
     *
     * @param eventoId evento de comparecimento que causou a sincronizacao, ou
     *                 nulo no reprocessamento
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Resultado sincronizar(Long atendimentoId, Long eventoId) {
        Optional<Atendimento> travado = atendimentos.bloquear(atendimentoId);
        if (travado.isEmpty()) {
            return Resultado.SEM_MUDANCA;
        }
        Atendimento atendimento = travado.get();
        Optional<LancamentoDePontos> ativo = lancamentos.creditoAtivo(atendimentoId);
        boolean realizado = atendimento.getStatus() == AtendimentoStatus.REALIZADO;
        if (realizado && ativo.isEmpty()) {
            return creditar(atendimento, eventoId);
        }
        if (!realizado && ativo.isPresent()) {
            movimentacao.lancar(atendimento.getCliente().getId(), estabelecimentoDe(atendimento),
                    Movimento.estorno(ativo.get(), eventoId));
            return Resultado.ESTORNADO;
        }
        return Resultado.SEM_MUDANCA;
    }

    private Resultado creditar(Atendimento atendimento, Long eventoId) {
        PontosDoAtendimento pontos = calculo.calcular(atendimento);
        if (pontos.total() <= 0) {
            return Resultado.SEM_PONTOS;
        }
        Long estabelecimentoId = estabelecimentoDe(atendimento);
        VersaoDeRegra versao = versoes.findByEstabelecimentoIdAndNumero(estabelecimentoId, pontos.versao())
                .orElseThrow();
        movimentacao.lancar(atendimento.getCliente().getId(), estabelecimentoId,
                Movimento.creditoDeAtendimento(atendimento, pontos.total(), versao, eventoId));
        return Resultado.CREDITADO;
    }

    private static Long estabelecimentoDe(Atendimento atendimento) {
        return atendimento.getProfissional().getUnidade().getEstabelecimento().getId();
    }
}
