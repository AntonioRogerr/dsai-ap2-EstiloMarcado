package br.ufpa.dsai.estilomarcado.fidelidade;

import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.agendamento.AgendamentoService;
import br.ufpa.dsai.estilomarcado.agendamento.model.Atendimento;
import br.ufpa.dsai.estilomarcado.agendamento.model.AtendimentoStatus;
import br.ufpa.dsai.estilomarcado.agendamento.repository.AtendimentoRepository;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RecursoNaoEncontradoException;
import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;

/**
 * Pontos que um atendimento vale pela regra do estabelecimento vigente no
 * inicio dele. Nao grava nada: a carteira usa o mesmo calculo para creditar.
 */
@Service
public class PontosDoAtendimentoService {

    private final VersaoDeRegraRepository versoes;
    private final AtendimentoRepository atendimentos;
    private final AgendamentoService agenda;

    public PontosDoAtendimentoService(VersaoDeRegraRepository versoes, AtendimentoRepository atendimentos,
                                      AgendamentoService agenda) {
        this.versoes = versoes;
        this.atendimentos = atendimentos;
        this.agenda = agenda;
    }

    /**
     * Para quem pode ver o atendimento: o cliente dono, ou a recepcao e o
     * administrador da filial. O acesso e o mesmo do detalhe do agendamento.
     */
    @Transactional(readOnly = true)
    public PontosDoAtendimento previstos(Long atendimentoId) {
        agenda.detalhar(atendimentoId);
        Atendimento atendimento = atendimentos.findById(atendimentoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("agendamento nao encontrado"));
        return calcular(atendimento);
    }

    /**
     * Calcula sem conferir permissao, para uso interno. O atendimento ainda
     * nao grava a variacao escolhida, entao valem os bonus do servico e da
     * categoria que o servico tem agora.
     */
    @Transactional(readOnly = true)
    public PontosDoAtendimento calcular(Atendimento atendimento) {
        Long estabelecimentoId = atendimento.getProfissional().getUnidade().getEstabelecimento().getId();
        Instant inicio = atendimento.inicioNoTempo();
        Optional<VersaoDeRegra> versao = versoes.vigenteEm(estabelecimentoId, inicio);
        Servico servico = atendimento.getServico();
        CalculoDePontos.Atendido atendido = new CalculoDePontos.Atendido(
                atendimento.getStatus() == AtendimentoStatus.REALIZADO, servico.getId(), null,
                servico.getCategoria() == null ? null : servico.getCategoria().getId(),
                atendimento.getPrecoAcordado());
        PontosCalculados pontos = CalculoDePontos.calcular(versao.map(VersaoDeRegra::regra).orElse(null), atendido);
        return PontosDoAtendimento.de(atendimento.getId(), atendimento.getStatus(), inicio,
                versao.map(VersaoDeRegra::getNumero).orElse(null), pontos);
    }
}
