package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.fidelidade.AcessoAoPrograma;

/**
 * Clientes do estabelecimento com pontos que vencem nos proximos dias, para a
 * equipe avisar antes de os pontos expirarem. Nao grava nada.
 */
@Service
public class PontosAVencerService {

    public static final int DIAS_PADRAO = 30;
    public static final int DIAS_MAXIMOS = 365;

    /** Um cliente com pontos no prazo. */
    public record Cliente(Long clienteId, String clienteNome, String telefoneContato, long pontos,
                          Instant primeiroVencimento, long saldo) {}

    /** Pagina de clientes, com o total de clientes e de pontos no prazo. */
    public record Pagina(int dias, Instant ate, List<Cliente> itens, int pagina, int tamanho, long total,
                         int totalPaginas, long pontos) {}

    private final AcessoAoPrograma acesso;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public PontosAVencerService(AcessoAoPrograma acesso, JdbcTemplate jdbc, Clock clock) {
        this.acesso = acesso;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Pagina listar(Long estabelecimentoId, Integer dias, Integer pagina, Integer tamanho) {
        acesso.exigirEquipe(estabelecimentoId);
        int prazo = prazo(dias);
        Pageable paginacao = ConsultaDeCarteiras.pagina(pagina, tamanho);
        Instant ate = clock.instant().plus(Duration.ofDays(prazo));
        Timestamp limite = Timestamp.from(ate);

        long[] totais = jdbc.queryForObject("""
                select count(distinct c.cliente_id), coalesce(sum(l.restante), 0)
                  from lote_pontos l
                  join carteira_pontos c on c.id = l.carteira_id
                 where c.estabelecimento_id = ? and l.restante > 0 and l.vence_em <= ?
                """, (rs, linha) -> new long[] {rs.getLong(1), rs.getLong(2)}, estabelecimentoId, limite);
        List<Cliente> itens = jdbc.query("""
                select cl.id, cl.nome, cl.telefone_contato, sum(l.restante), min(l.vence_em), c.saldo
                  from lote_pontos l
                  join carteira_pontos c on c.id = l.carteira_id
                  join cliente cl on cl.id = c.cliente_id
                 where c.estabelecimento_id = ? and l.restante > 0 and l.vence_em <= ?
                 group by cl.id, cl.nome, cl.telefone_contato, c.saldo
                 order by min(l.vence_em), cl.nome, cl.id
                 limit ? offset ?
                """,
                (rs, linha) -> new Cliente(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getLong(4),
                        rs.getTimestamp(5).toInstant(), rs.getLong(6)),
                estabelecimentoId, limite, paginacao.getPageSize(), paginacao.getOffset());
        long total = totais[0];
        int totalPaginas = (int) ((total + paginacao.getPageSize() - 1) / paginacao.getPageSize());
        return new Pagina(prazo, ate, itens, paginacao.getPageNumber(), paginacao.getPageSize(), total,
                totalPaginas, totais[1]);
    }

    /** Prazo em dias, de 1 a 365; nulo vale o padrao de 30. */
    static int prazo(Integer dias) {
        int prazo = dias == null ? DIAS_PADRAO : dias;
        if (prazo < 1 || prazo > DIAS_MAXIMOS) {
            throw new IllegalArgumentException("dias deve ficar entre 1 e " + DIAS_MAXIMOS);
        }
        return prazo;
    }
}
