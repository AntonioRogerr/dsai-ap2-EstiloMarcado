package br.ufpa.dsai.estilomarcado.fidelidade;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import br.ufpa.dsai.estilomarcado.fidelidade.VersaoDeRegraResponse.BonusResponse;

/**
 * O que o publico ve do programa: so as regras que valem agora, sem autor,
 * motivo, historico ou versoes futuras. Sem versao vigente, ou numa pausa, o
 * programa aparece inativo e sem regras.
 */
public record ProgramaPublicoResponse(Long estabelecimentoId, String estabelecimentoNome, boolean programaAtivo,
                                      Instant vigenteDesde, Integer pontosPorAtendimento, Integer pontosPorFaixa,
                                      BigDecimal valorDaFaixa, Integer limitePorAtendimento,
                                      List<BonusResponse> bonus) {

    static ProgramaPublicoResponse inativo(Long estabelecimentoId, String nome) {
        return new ProgramaPublicoResponse(estabelecimentoId, nome, false, null, null, null, null, null, List.of());
    }

    static ProgramaPublicoResponse de(Long estabelecimentoId, String nome, VersaoDeRegra versao) {
        if (!versao.isProgramaAtivo()) {
            return inativo(estabelecimentoId, nome);
        }
        return new ProgramaPublicoResponse(estabelecimentoId, nome, true, versao.getVigenteDesde(),
                versao.getPontosPorAtendimento(), versao.getPontosPorFaixa(), versao.getValorDaFaixa(),
                versao.getLimitePorAtendimento(), versao.getBonus().stream().map(BonusResponse::de).toList());
    }
}
