package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Origem;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo;

/** Regras puras dos lotes e dos movimentos, sem banco. */
class LotesEMovimentosTest {

    static final Instant AGORA = Instant.parse("2026-10-01T12:00:00Z");

    @Test
    void loteConsomeAteORestanteENuncaFicaNegativo() {
        LoteDePontos lote = lote(30, null);
        assertEquals(10, lote.consumir(10));
        assertEquals(20, lote.getRestante());
        assertEquals(20, lote.consumir(50));
        assertEquals(0, lote.getRestante());
        assertEquals(0, lote.consumir(5));
        assertEquals(0, lote.consumir(-3));
        assertEquals(30, lote.getPontos());
    }

    @Test
    void loteSemPontosNaoExiste() {
        assertThrows(IllegalArgumentException.class, () -> lote(0, null));
        assertThrows(IllegalArgumentException.class, () -> lote(-1, null));
    }

    @Test
    void loteVenceNoInstanteExatoDoVencimento() {
        LoteDePontos lote = lote(10, AGORA);
        assertFalse(lote.vencidoEm(AGORA.minusNanos(1)));
        assertTrue(lote.vencidoEm(AGORA));
        assertTrue(lote.vencidoEm(AGORA.plusSeconds(1)));
        assertFalse(lote(10, null).vencidoEm(Instant.MAX));
    }

    @Test
    void movimentoSemPontosERecusado() {
        assertThrows(IllegalArgumentException.class, () -> Movimento.ajuste(Tipo.CREDITO, 0, null, "x"));
        assertThrows(IllegalArgumentException.class, () -> Movimento.ajuste(Tipo.DEBITO, -5, null, "x"));
    }

    @Test
    void ajusteSoCreditaOuDebita() {
        assertThrows(IllegalArgumentException.class, () -> Movimento.ajuste(Tipo.ESTORNO, 5, null, "x"));
        assertThrows(IllegalArgumentException.class, () -> Movimento.ajuste(Tipo.EXPIRACAO, 5, null, "x"));
        Movimento ajuste = Movimento.ajuste(Tipo.DEBITO, 5, null, "uso");
        assertEquals(Origem.AJUSTE, ajuste.origem());
        assertEquals("uso", ajuste.motivo());
    }

    @Test
    void expiracaoLevaOQueRestaNoLote() {
        LoteDePontos lote = lote(30, AGORA);
        lote.consumir(12);
        Movimento expiracao = Movimento.expiracao(lote);
        assertEquals(Tipo.EXPIRACAO, expiracao.tipo());
        assertEquals(Origem.VALIDADE, expiracao.origem());
        assertEquals(18, expiracao.pontos());
        assertEquals(lote, expiracao.lote());
    }

    @Test
    void soOCreditoSomaNoSaldo() {
        assertEquals(1, Tipo.CREDITO.sinal());
        assertEquals(-1, Tipo.DEBITO.sinal());
        assertEquals(-1, Tipo.ESTORNO.sinal());
        assertEquals(-1, Tipo.EXPIRACAO.sinal());
    }

    private static LoteDePontos lote(long pontos, Instant venceEm) {
        return new LoteDePontos(null, null, pontos, venceEm);
    }
}
