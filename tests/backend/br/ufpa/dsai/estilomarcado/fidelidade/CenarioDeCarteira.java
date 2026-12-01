package br.ufpa.dsai.estilomarcado.fidelidade;

import java.time.Instant;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.MovimentacaoDePontos;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.Movimento;

/**
 * Base dos testes da carteira: os estabelecimentos da fidelidade e atalhos
 * para lancar e conferir saldo, lancamentos e lotes direto no banco.
 */
abstract class CenarioDeCarteira extends CenarioDeFidelidade {

    @Autowired MovimentacaoDePontos movimentacao;
    @Autowired TransactionTemplate transacao;

    /** Regra do Centro desde agora: 10 por atendimento, 1 a cada R$ 10 e 5 no Corte (20 no Corte de R$ 50). */
    void publicarRegraDoCentro() throws Exception {
        publicar(centro.admin(), centro, """
                {"pontosPorAtendimento": 10, "pontosPorFaixa": 1, "valorDaFaixa": 10,
                 "bonus": [{"servicoId": %d, "pontos": 5}]}""".formatted(centro.corte().getId()))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isCreated());
    }

    /** A recepcao do Centro corrige o resultado do atendimento. */
    void corrigir(long atendimento, String resultado) throws Exception {
        como(centro.recepcao(),
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(
                        "/api/agendamentos/{id}/comparecimento", atendimento),
                "{\"resultado\":\"" + resultado + "\",\"motivo\":\"engano no registro\"}")
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
    }

    /** Grava o resultado direto no banco, como se o credito depois do commit tivesse falhado. */
    void marcarSemPassarPelaCarteira(long id, String status) {
        jdbc.update("""
                update atendimento set status = ?, registrado_em = ?, registrado_por = ? where id = ?""",
                status, java.sql.Timestamp.from(RELOGIO.instant()), centro.recepcao().getId(), id);
    }

    /** Cliente avulso, sem conta, so com o nome. */
    long clienteAvulso(String nome) {
        return jdbc.queryForObject("insert into cliente(nome) values (?) returning id", Long.class, nome);
    }

    /** Cliente do atendimento. */
    long clienteDo(long atendimento) {
        return jdbc.queryForObject("select cliente_id from atendimento where id = ?", Long.class, atendimento);
    }

    /** Validade gravada direto no banco, como se o gestor a tivesse alterado. */
    void validade(Equipe equipe, Integer dias) {
        jdbc.update("""
                insert into validade_pontos(estabelecimento_id, dias, atualizada_por, atualizada_em)
                values (?, ?, ?, now()) on conflict (estabelecimento_id) do update set dias = excluded.dias""",
                estabelecimento(equipe), dias, equipe.admin().getId());
    }

    LancamentoDePontos ajustar(long cliente, Equipe equipe, Tipo tipo, long pontos) {
        return transacao.execute(status -> movimentacao.lancar(cliente, estabelecimento(equipe),
                Movimento.ajuste(tipo, pontos, equipe.admin(), "ajuste de teste")));
    }

    long saldo(long cliente, Equipe equipe) {
        List<Long> saldo = jdbc.queryForList("""
                select saldo from carteira_pontos where cliente_id = ? and estabelecimento_id = ?""", Long.class,
                cliente, estabelecimento(equipe));
        return saldo.isEmpty() ? 0 : saldo.get(0);
    }

    /** Pontos com sinal dos lancamentos da carteira, do mais antigo para o mais novo. */
    List<Long> pontosLancados(long cliente, Equipe equipe) {
        return jdbc.queryForList("""
                select l.pontos from lancamento_pontos l join carteira_pontos c on c.id = l.carteira_id
                 where c.cliente_id = ? and c.estabelecimento_id = ? order by l.id""", Long.class,
                cliente, estabelecimento(equipe));
    }

    List<String> tiposLancados(long cliente, Equipe equipe) {
        return jdbc.queryForList("""
                select l.tipo from lancamento_pontos l join carteira_pontos c on c.id = l.carteira_id
                 where c.cliente_id = ? and c.estabelecimento_id = ? order by l.id""", String.class,
                cliente, estabelecimento(equipe));
    }

    /** Restante de cada lote da carteira, na ordem em que foram abertos. */
    List<Long> restantes(long cliente, Equipe equipe) {
        return jdbc.queryForList("""
                select l.restante from lote_pontos l join carteira_pontos c on c.id = l.carteira_id
                 where c.cliente_id = ? and c.estabelecimento_id = ? order by l.id""", Long.class,
                cliente, estabelecimento(equipe));
    }

    Instant vencimentoDoLote(long credito) {
        java.sql.Timestamp vence = jdbc.queryForObject("select vence_em from lote_pontos where credito_id = ?",
                java.sql.Timestamp.class, credito);
        return vence == null ? null : vence.toInstant();
    }

    /** A soma dos lotes e sempre o saldo, quando positivo, ou zero. */
    void assertLotesBatemComOSaldo(long cliente, Equipe equipe) {
        long lotes = restantes(cliente, equipe).stream().mapToLong(Long::longValue).sum();
        assertEquals(Math.max(0, saldo(cliente, equipe)), lotes);
    }
}
