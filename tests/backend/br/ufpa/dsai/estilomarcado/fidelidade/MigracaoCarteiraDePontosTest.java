package br.ufpa.dsai.estilomarcado.fidelidade;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Restricoes da V104 no banco real: carteira, lancamentos, lotes e validade. */
class MigracaoCarteiraDePontosTest extends CenarioDeFidelidade {

    private static final String LANCAMENTO = """
            insert into lancamento_pontos(carteira_id, tipo, origem, pontos, saldo_apos, ocorrido_em,
                atendimento_id, estorna_id, lote_id, autor_id, motivo)
            values (?, ?, ?, ?, ?, now(), ?, ?, ?, ?, ?) returning id
            """;

    long carteira;
    long atendimento;
    long admin;

    @BeforeEach
    void montar() throws Exception {
        montarEstabelecimentos();
        admin = centro.admin().getId();
        atendimento = reserva(cliente("Joana"), SEGUNDA.atTime(10, 0));
        long cliente = jdbc.queryForObject("select cliente_id from atendimento where id = ?", Long.class,
                atendimento);
        carteira = jdbc.queryForObject("""
                insert into carteira_pontos(cliente_id, estabelecimento_id) values (?, ?) returning id""",
                Long.class, cliente, estabelecimento(centro));
    }

    @Test
    void carteiraEUnicaPorClienteEEstabelecimento() {
        long cliente = jdbc.queryForObject("select cliente_id from carteira_pontos", Long.class);
        assertRecusa("insert into carteira_pontos(cliente_id, estabelecimento_id) values (?, ?)", cliente,
                estabelecimento(centro));
        jdbc.update("insert into carteira_pontos(cliente_id, estabelecimento_id) values (?, ?)", cliente,
                estabelecimento(norte));
        assertEquals(0, contar("select saldo from carteira_pontos where id = ?", carteira));
    }

    @Test
    void creditoDeAtendimentoEEstornoAceitos() {
        long credito = credito(20);
        lancar("ESTORNO", "ATENDIMENTO", -20, 0, atendimento, credito, null, null, null);
        assertEquals(2, contar("select count(*) from lancamento_pontos"));
    }

    @Test
    void sinalDosPontosSegueOTipo() {
        assertRecusaLancamento("CREDITO", "AJUSTE", -5, -5, null, null, null, admin, "cortesia");
        assertRecusaLancamento("CREDITO", "AJUSTE", 0, 0, null, null, null, admin, "cortesia");
        assertRecusaLancamento("DEBITO", "AJUSTE", 5, 5, null, null, null, admin, "cortesia");
        lancar("CREDITO", "AJUSTE", 5, 5, null, null, null, admin, "cortesia");
        lancar("DEBITO", "AJUSTE", -5, 0, null, null, null, admin, "uso");
    }

    @Test
    void tipoEOrigemPrecisamCombinar() {
        assertRecusaLancamento("BONUS", "AJUSTE", 5, 5, null, null, null, admin, "x");
        assertRecusaLancamento("CREDITO", "VALIDADE", 5, 5, null, null, null, null, null);
        assertRecusaLancamento("CREDITO", "ATENDIMENTO", 5, 5, null, null, null, null, null);
        assertRecusaLancamento("CREDITO", "AJUSTE", 5, 5, atendimento, null, null, admin, "x");
        assertRecusaLancamento("CREDITO", "AJUSTE", 5, 5, null, null, null, admin, null);
        assertRecusaLancamento("CREDITO", "AJUSTE", 5, 5, null, null, null, null, "sem autor");
    }

    @Test
    void estornoPrecisaDoCreditoEAconteceUmaVez() {
        long credito = credito(20);
        assertRecusaLancamento("ESTORNO", "ATENDIMENTO", -20, 0, atendimento, null, null, null, null);
        assertRecusaLancamento("DEBITO", "AJUSTE", -5, 15, null, credito, null, admin, "x");
        lancar("ESTORNO", "ATENDIMENTO", -20, 0, atendimento, credito, null, null, null);
        assertRecusaLancamento("ESTORNO", "ATENDIMENTO", -20, -20, atendimento, credito, null, null, null);
    }

    @Test
    void loteGuardaORestanteDentroDoCreditoEExpiraUmaVez() {
        long credito = credito(20);
        assertRecusa(LOTE, carteira, credito, 20, 21);
        assertRecusa(LOTE, carteira, credito, 20, -1);
        assertRecusa(LOTE, carteira, credito, 0, 0);
        long lote = jdbc.queryForObject(LOTE + " returning id", Long.class, carteira, credito, 20, 20);
        assertRecusa(LOTE, carteira, credito, 5, 5);
        assertRecusaLancamento("EXPIRACAO", "AJUSTE", -20, 0, null, null, lote, admin, "x");
        assertRecusaLancamento("EXPIRACAO", "VALIDADE", -20, 0, null, null, null, null, null);
        lancar("EXPIRACAO", "VALIDADE", -20, 0, null, null, lote, null, null);
        assertRecusaLancamento("EXPIRACAO", "VALIDADE", -20, -20, null, null, lote, null, null);
    }

    @Test
    void validadeVaiDeUmDiaACincoAnosOuNenhuma() {
        String validade = """
                insert into validade_pontos(estabelecimento_id, dias, atualizada_por, atualizada_em)
                values (?, ?, ?, now()) on conflict (estabelecimento_id) do update set dias = excluded.dias""";
        assertRecusa(validade, estabelecimento(centro), 0, admin);
        assertRecusa(validade, estabelecimento(centro), 1826, admin);
        jdbc.update(validade, estabelecimento(centro), 1825, admin);
        jdbc.update(validade, estabelecimento(centro), null, admin);
        assertEquals(1, contar("select count(*) from validade_pontos where dias is null"));
    }

    @Test
    void limpezaDosCenariosApagaAsCarteiras() {
        credito(20);
        jdbc.execute("TRUNCATE TABLE estabelecimento, unidade, usuario, cliente RESTART IDENTITY CASCADE");
        assertEquals(0, contar("select count(*) from lancamento_pontos"));
        assertEquals(0, contar("select count(*) from carteira_pontos"));
    }

    private static final String LOTE = """
            insert into lote_pontos(carteira_id, credito_id, pontos, restante) values (?, ?, ?, ?)""";

    private long credito(long pontos) {
        return lancar("CREDITO", "ATENDIMENTO", pontos, pontos, atendimento, null, null, null, null);
    }

    private long lancar(String tipo, String origem, long pontos, long saldo, Long atendimentoId, Long estorna,
                        Long lote, Long autor, String motivo) {
        return jdbc.queryForObject(LANCAMENTO, Long.class, carteira, tipo, origem, pontos, saldo, atendimentoId,
                estorna, lote, autor, motivo);
    }

    private void assertRecusaLancamento(String tipo, String origem, long pontos, long saldo, Long atendimentoId,
                                        Long estorna, Long lote, Long autor, String motivo) {
        assertThrows(DataIntegrityViolationException.class,
                () -> lancar(tipo, origem, pontos, saldo, atendimentoId, estorna, lote, autor, motivo));
    }

    private void assertRecusa(String sql, Object... parametros) {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, parametros));
    }
}
