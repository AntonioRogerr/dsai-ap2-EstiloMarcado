package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import br.ufpa.dsai.estilomarcado.agendamento.model.Atendimento;
import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.fidelidade.VersaoDeRegra;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Origem;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo;

/**
 * O que se quer lancar numa carteira, antes de gravar. {@code pontos} e
 * sempre positivo; o sinal vem do tipo.
 */
public record Movimento(Tipo tipo, Origem origem, long pontos, Atendimento atendimento, Long eventoId,
                        VersaoDeRegra versao, LancamentoDePontos estorna, LoteDePontos lote, Usuario autor,
                        String motivo) {

    /** Maior quantidade de pontos de um debito ou ajuste. */
    public static final long PONTOS_MAXIMOS = 100_000;

    public Movimento {
        if (pontos <= 0) {
            throw new IllegalArgumentException("movimento sem pontos");
        }
    }

    /** Credito dos pontos de um atendimento realizado pela versao vigente no inicio dele. */
    public static Movimento creditoDeAtendimento(Atendimento atendimento, long pontos, VersaoDeRegra versao,
                                                 Long eventoId) {
        return new Movimento(Tipo.CREDITO, Origem.ATENDIMENTO, pontos, atendimento, eventoId, versao, null, null,
                null, null);
    }

    /** Desfaz o credito ativo de um atendimento que deixou de ser realizado. */
    public static Movimento estorno(LancamentoDePontos credito, Long eventoId) {
        return new Movimento(Tipo.ESTORNO, Origem.ATENDIMENTO, credito.getPontos(), credito.getAtendimento(),
                eventoId, credito.getVersaoRegra(), credito, null, null, null);
    }

    /** Credito ou debito manual, com quem fez e por que. */
    public static Movimento ajuste(Tipo tipo, long pontos, Usuario autor, String motivo) {
        if (tipo != Tipo.CREDITO && tipo != Tipo.DEBITO) {
            throw new IllegalArgumentException("ajuste so credita ou debita");
        }
        return new Movimento(tipo, Origem.AJUSTE, pontos, null, null, null, null, null, autor, motivo);
    }

    /** Pontos que restavam num lote vencido. */
    public static Movimento expiracao(LoteDePontos lote) {
        return new Movimento(Tipo.EXPIRACAO, Origem.VALIDADE, lote.getRestante(), null, null, null, null, lote,
                null, null);
    }
}
