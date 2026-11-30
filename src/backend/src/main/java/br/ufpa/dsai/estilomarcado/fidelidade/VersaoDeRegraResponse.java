package br.ufpa.dsai.estilomarcado.fidelidade;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import br.ufpa.dsai.estilomarcado.fidelidade.LinhaDoTempo.Situacao;

/** Versao como a equipe ve: configuracao, vigencia calculada e autoria. */
public record VersaoDeRegraResponse(int numero, Situacao situacao, Instant vigenteDesde, Instant vigenteAte,
                                    boolean programaAtivo, int pontosPorAtendimento, int pontosPorFaixa,
                                    BigDecimal valorDaFaixa, Integer limitePorAtendimento,
                                    List<BonusResponse> bonus, String motivo, String criadaPor,
                                    Instant criadaEm, String canceladaPor, Instant canceladaEm) {

    public record BonusResponse(Long servicoId, String servicoNome, Long variacaoId, String variacaoNome,
                                Long categoriaId, String categoriaNome, int pontos) {

        static BonusResponse de(BonusDaVersao bonus) {
            return new BonusResponse(bonus.getServicoId(), bonus.getServicoNome(), bonus.getVariacaoId(),
                    bonus.getVariacaoNome(), bonus.getCategoriaId(), bonus.getCategoriaNome(), bonus.getPontos());
        }
    }

    /** Monta a resposta com a situacao e o fim que a linha do tempo calcula para a versao. */
    static VersaoDeRegraResponse de(VersaoDeRegra versao, LinhaDoTempo linha, Instant agora) {
        LinhaDoTempo.Marco marco = versao.marco();
        return new VersaoDeRegraResponse(versao.getNumero(), linha.situacao(marco, agora), versao.getVigenteDesde(),
                linha.fimDe(marco).orElse(null), versao.isProgramaAtivo(), versao.getPontosPorAtendimento(),
                versao.getPontosPorFaixa(), versao.getValorDaFaixa(), versao.getLimitePorAtendimento(),
                versao.getBonus().stream().map(BonusResponse::de).toList(), versao.getMotivo(),
                versao.getCriadaPor().getNome(), versao.getCriadaEm(),
                versao.getCanceladaPor() == null ? null : versao.getCanceladaPor().getNome(),
                versao.getCanceladaEm());
    }
}
