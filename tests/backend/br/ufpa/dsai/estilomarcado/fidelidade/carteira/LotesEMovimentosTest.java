package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Origem;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo;

/** Regras puras dos lotes, dos movimentos e da validade, sem banco. */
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
    void consumoPercorreOsLotesNaOrdemEDevolveOQueFaltou() {
        LoteDePontos primeiro = lote(5, null);
        LoteDePontos segundo = lote(10, null);
        assertEquals(0, MovimentacaoDePontos.consumir(List.of(primeiro, segundo), 12));
        assertEquals(0, primeiro.getRestante());
        assertEquals(3, segundo.getRestante());
        assertEquals(7, MovimentacaoDePontos.consumir(List.of(primeiro, segundo), 10));
        assertEquals(0, segundo.getRestante());
        assertEquals(4, MovimentacaoDePontos.consumir(List.of(), 4));
    }

    @Test
    void consumoDeZeroNaoTocaOsLotes() {
        LoteDePontos lote = lote(5, null);
        assertEquals(0, MovimentacaoDePontos.consumir(List.of(lote), 0));
        assertEquals(5, lote.getRestante());
    }

    @Test
    void vencimentoSomaOsDiasAoCreditoOuNaoExiste() {
        assertEquals(Instant.parse("2026-10-31T12:00:00Z"), ValidadeDosPontos.vencimento(30, AGORA));
        assertEquals(Instant.parse("2026-10-02T12:00:00Z"), ValidadeDosPontos.vencimento(1, AGORA));
        assertNull(ValidadeDosPontos.vencimento(null, AGORA));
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
