package br.ufpa.dsai.estilomarcado.fidelidade;

import static br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.CREDITO;
import static br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.DEBITO;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import br.ufpa.dsai.estilomarcado.fidelidade.carteira.ExpiracaoDePontos;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos;

/** Expiracao dos lotes vencidos pela validade do estabelecimento. */
class ExpiracaoDePontosTest extends CenarioDeCarteira {

    static final Instant VENCE = AGORA.plus(Duration.ofDays(30));

    @Autowired ExpiracaoDePontos expiracao;

    long joana;

    @BeforeEach
    void montar() {
        montarEstabelecimentos();
        joana = clienteAvulso("Joana");
        validade(centro, 30);
    }

    @Test
    void loteVenceNoInstanteExatoDoVencimento() {
        LancamentoDePontos credito = ajustar(joana, centro, CREDITO, 30);
        RELOGIO.irPara(VENCE.minusSeconds(1));
        assertEquals(0, expiracao.expirar());
        assertEquals(30, saldo(joana, centro));

        RELOGIO.irPara(VENCE);
        assertEquals(1, expiracao.expirar());
        assertEquals(0, saldo(joana, centro));
        assertEquals(List.of(30L, -30L), pontosLancados(joana, centro));
        long lote = jdbc.queryForObject("select id from lote_pontos where credito_id = ?", Long.class,
                credito.getId());
        assertEquals(lote, jdbc.queryForObject("""
                select lote_id from lancamento_pontos where tipo = 'EXPIRACAO'""", Long.class));
        assertEquals("VALIDADE", jdbc.queryForObject("""
                select origem from lancamento_pontos where tipo = 'EXPIRACAO'""", String.class));
    }

    @Test
    void loteNuncaExpiraDuasVezes() {
        ajustar(joana, centro, CREDITO, 30);
        RELOGIO.irPara(VENCE.plus(Duration.ofDays(1)));
        assertEquals(1, expiracao.expirar());
        assertEquals(0, expiracao.expirar());
        assertEquals(1, contar("select count(*) from lancamento_pontos where tipo = 'EXPIRACAO'"));
    }

    @Test
    void duasExecucoesJuntasExpiramOLoteUmaVez() throws Exception {
        ajustar(joana, centro, CREDITO, 30);
        RELOGIO.irPara(VENCE);
        CompletableFuture<Integer> primeira = CompletableFuture.supplyAsync(expiracao::expirar);
        CompletableFuture<Integer> segunda = CompletableFuture.supplyAsync(expiracao::expirar);
        assertEquals(1, primeira.get() + segunda.get());
        assertEquals(0, saldo(joana, centro));
        assertEquals(1, contar("select count(*) from lancamento_pontos where tipo = 'EXPIRACAO'"));
    }

    @Test
    void expiraSoOQueRestavaNoLote() {
        ajustar(joana, centro, CREDITO, 30);
        ajustar(joana, centro, DEBITO, 12);
        RELOGIO.irPara(VENCE);
        expiracao.expirar();
        assertEquals(List.of(30L, -12L, -18L), pontosLancados(joana, centro));
        assertEquals(0, saldo(joana, centro));
    }

    @Test
    void loteGastoInteiroNaoGeraExpiracao() {
        ajustar(joana, centro, CREDITO, 30);
        ajustar(joana, centro, DEBITO, 30);
        RELOGIO.irPara(VENCE);
        assertEquals(0, expiracao.expirar());
        assertEquals(List.of("CREDITO", "DEBITO"), tiposLancados(joana, centro));
    }

    @Test
    void loteSemVencimentoNuncaExpira() {
        validade(centro, null);
        ajustar(joana, centro, CREDITO, 30);
        RELOGIO.irPara(AGORA.plus(Duration.ofDays(5000)));
        assertEquals(0, expiracao.expirar());
        assertEquals(30, saldo(joana, centro));
    }

    @Test
    void expiraSoOsLotesVencidos() {
        ajustar(joana, centro, CREDITO, 30);
        validade(centro, 60);
        ajustar(joana, centro, CREDITO, 20);
        RELOGIO.irPara(VENCE);
        assertEquals(1, expiracao.expirar());
        assertEquals(20, saldo(joana, centro));
        assertEquals(List.of(0L, 20L), restantes(joana, centro));
        assertLotesBatemComOSaldo(joana, centro);
    }

    @Test
    void expiraLotesDeVariasCarteirasEEstabelecimentos() {
        long lia = clienteAvulso("Lia");
        validade(norte, 30);
        ajustar(joana, centro, CREDITO, 30);
        ajustar(lia, centro, CREDITO, 10);
        ajustar(joana, norte, CREDITO, 5);
        RELOGIO.irPara(VENCE);
        assertEquals(3, expiracao.expirar());
        assertEquals(0, saldo(joana, centro));
        assertEquals(0, saldo(lia, centro));
        assertEquals(0, saldo(joana, norte));
    }

    @Test
    void estornoDeCreditoJaExpiradoDeixaSaldoNegativo() throws Exception {
        validade(centro, 1);
        publicarRegraDoCentro();
        long atendimento = reserva(cliente("Rita"), SEGUNDA.atTime(10, 0));
        long rita = clienteDo(atendimento);
        chegarEm(SEGUNDA.atTime(11, 0));
        registrar(atendimento, "REALIZADO");
        RELOGIO.irPara(RELOGIO.instant().plus(Duration.ofDays(1)));
        assertEquals(1, expiracao.expirar());
        corrigir(atendimento, "NAO_COMPARECEU");
        assertEquals(List.of("CREDITO", "EXPIRACAO", "ESTORNO"), tiposLancados(rita, centro));
        assertEquals(-20, saldo(rita, centro));
    }
}
