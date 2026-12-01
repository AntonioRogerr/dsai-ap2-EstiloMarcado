package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

import br.ufpa.dsai.estilomarcado.autenticacao.model.EstadoConta;
import br.ufpa.dsai.estilomarcado.autenticacao.model.PerfilUsuario;
import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo;

/** Paginacao e itens do extrato, sem banco. */
class ConsultaDeCarteirasTest {

    @Test
    void paginaPadraoEAPrimeiraComVinteItens() {
        Pageable pagina = ConsultaDeCarteiras.pagina(null, null);
        assertEquals(0, pagina.getPageNumber());
        assertEquals(20, pagina.getPageSize());
    }

    @Test
    void tamanhoVaiDeUmACem() {
        assertEquals(1, ConsultaDeCarteiras.pagina(0, 1).getPageSize());
        assertEquals(100, ConsultaDeCarteiras.pagina(3, 100).getPageSize());
        assertEquals(3, ConsultaDeCarteiras.pagina(3, 100).getPageNumber());
        assertThrows(IllegalArgumentException.class, () -> ConsultaDeCarteiras.pagina(0, 0));
        assertThrows(IllegalArgumentException.class, () -> ConsultaDeCarteiras.pagina(0, 101));
    }

    @Test
    void paginaNegativaERecusada() {
        assertThrows(IllegalArgumentException.class, () -> ConsultaDeCarteiras.pagina(-1, 10));
    }

    @Test
    void ajusteMostraOAutorSoParaAEquipe() {
        LancamentoDePontos ajuste = lancamento(Movimento.ajuste(Tipo.DEBITO, 8, autor("Marta"), "troca"), 12);
        ExtratoDePontos.Item daEquipe = ConsultaDeCarteiras.item(ajuste, null, true);
        ExtratoDePontos.Item doCliente = ConsultaDeCarteiras.item(ajuste, null, false);
        assertEquals("Marta", daEquipe.autorNome());
        assertNull(doCliente.autorNome());
        assertEquals(-8, doCliente.pontos());
        assertEquals(12, doCliente.saldoApos());
        assertEquals("troca", doCliente.motivo());
        assertNull(doCliente.atendimento());
        assertNull(doCliente.versao());
    }

    @Test
    void creditoMostraOVencimentoDoLote() {
        LancamentoDePontos credito = lancamento(Movimento.ajuste(Tipo.CREDITO, 30, autor("Marta"), "cortesia"), 30);
        Instant vence = Instant.parse("2026-12-30T12:00:00Z");
        ExtratoDePontos.Item item = ConsultaDeCarteiras.item(credito, new LoteDePontos(null, credito, 30, vence),
                false);
        assertEquals(vence, item.venceEm());
        assertEquals(Tipo.CREDITO, item.tipo());
        assertNull(ConsultaDeCarteiras.item(credito, null, false).venceEm());
    }

    private static LancamentoDePontos lancamento(Movimento movimento, long saldo) {
        return new LancamentoDePontos(null, movimento, saldo, Instant.parse("2026-10-01T12:00:00Z"));
    }

    private static Usuario autor(String nome) {
        return new Usuario(nome, "marta@teste", "marta@teste", "x", PerfilUsuario.ADMINISTRADOR, EstadoConta.ATIVA,
                null, null);
    }
}
