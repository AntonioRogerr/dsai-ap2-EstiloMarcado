package br.ufpa.dsai.estilomarcado.fidelidade;

import java.time.Instant;
import java.util.List;

import br.ufpa.dsai.estilomarcado.agendamento.model.AtendimentoStatus;
import br.ufpa.dsai.estilomarcado.fidelidade.PontosCalculados.Linha;
import br.ufpa.dsai.estilomarcado.fidelidade.PontosCalculados.Motivo;

/**
 * Pontos de um atendimento pela versao vigente no inicio dele.
 *
 * @param versao numero da versao usada; nulo quando nao havia versao vigente
 */
public record PontosDoAtendimento(Long atendimentoId, AtendimentoStatus status, Instant inicio, Integer versao,
                                  Motivo motivo, long total, long bruto, boolean tetoAplicado, List<Linha> linhas) {

    static PontosDoAtendimento de(Long atendimentoId, AtendimentoStatus status, Instant inicio, Integer versao,
                                  PontosCalculados pontos) {
        return new PontosDoAtendimento(atendimentoId, status, inicio, versao, pontos.motivo(), pontos.total(),
                pontos.bruto(), pontos.tetoAplicado(), pontos.linhas());
    }
}
