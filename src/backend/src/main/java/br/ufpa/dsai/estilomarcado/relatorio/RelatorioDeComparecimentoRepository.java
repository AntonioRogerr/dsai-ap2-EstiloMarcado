package br.ufpa.dsai.estilomarcado.relatorio;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Consultas do relatorio de comparecimento. O dia de um atendimento e o dia
 * local do inicio; "ja comecou" compara o inicio, no fuso gravado na reserva,
 * com o instante informado.
 */
@Repository
public class RelatorioDeComparecimentoRepository {

    /** Contagens de um dia, hora cheia do inicio, profissional, servico e categoria (0 se sem categoria). */
    public record Celula(LocalDate dia, int hora, long profissionalId, String profissionalNome,
                         long servicoId, String servicoNome, long categoriaId, String categoriaNome,
                         Indicadores indicadores) {}

    /** Retorno dos clientes cuja ultima falta no recorte foi com o profissional. */
    public record RetornoPorProfissional(long id, String nome, RetornoDepoisDaFalta retorno) {}

    /** Categoria de servico da filial, para o filtro da tela. */
    public record Categoria(long id, String nome) {}

    /** Linha dos servicos sem categoria. */
    public static final long SEM_CATEGORIA = 0;

    /** Cliente com as contagens do periodo e o inicio local da ultima falta. */
    public record ClienteComFaltas(long clienteId, String nome, String telefone, long faltas,
                                   long realizados, long pendentes, LocalDateTime ultimaFalta) {}

    /** Uma falta registrada, com o servico acordado na reserva. */
    public record FaltaDoCliente(long atendimentoId, LocalDateTime inicio, String servico, String profissional,
                                 Instant registradoEm, String observacao) {}

    /** Recorte comum as consultas: filial, periodo e filtros opcionais. */
    public record Recorte(long unidadeId, PeriodoDoRelatorio periodo, Long servicoId, Long profissionalId,
                          Long categoriaId) {
        public Recorte(long unidadeId, PeriodoDoRelatorio periodo, Long servicoId, Long profissionalId) {
            this(unidadeId, periodo, servicoId, profissionalId, null);
        }
    }

    /** Atendimentos do recorte; os parametros vem de {@link #parametros}. */
    private static final String ATENDIMENTOS_DO_RECORTE = """
            from atendimento a
            join profissional p on p.id = a.profissional_id
            join unidade u on u.id = p.unidade_id
            join servico s on s.id = a.servico_id
            left join categoria_servico cat on cat.id = s.categoria_id
            join cliente c on c.id = a.cliente_id
            left join usuario conta on conta.id = c.usuario_id
            where p.unidade_id = ? and a.inicio >= ? and a.inicio < ?
              and (cast(? as bigint) is null or a.servico_id = ?)
              and (cast(? as bigint) is null or a.profissional_id = ?)
              and (cast(? as bigint) is null or s.categoria_id = ?)
            """;

    /** Contagens por status; o unico parametro e o instante de agora, em UTC. */
    private static final String CONTAGENS = """
            count(*) filter (where a.status = 'REALIZADO') as realizados,
            count(*) filter (where a.status = 'NAO_COMPARECEU') as faltas,
            count(*) filter (where a.status in ('AGENDADO','CONFIRMADO') and %1$s) as pendentes,
            count(*) filter (where a.status in ('AGENDADO','CONFIRMADO') and not %1$s) as futuros,
            count(*) filter (where a.status = 'CANCELADO') as cancelados
            """.formatted("(a.inicio at time zone coalesce(a.fuso_horario_agendamento, u.fuso_horario)) <= ?");

    private final JdbcTemplate jdbc;

    public RelatorioDeComparecimentoRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<String> fusoDaFilial(long unidadeId) {
        return jdbc.query("select fuso_horario from unidade where id = ?", (r, n) -> r.getString(1), unidadeId)
                .stream().findFirst();
    }

    public boolean servicoDaFilial(long servicoId, long unidadeId) {
        return existe("select exists(select 1 from servico where id = ? and unidade_id = ?)", servicoId, unidadeId);
    }

    public boolean profissionalDaFilial(long profissionalId, long unidadeId) {
        return existe("select exists(select 1 from profissional where id = ? and unidade_id = ?)",
                profissionalId, unidadeId);
    }

    public boolean categoriaDaFilial(long categoriaId, long unidadeId) {
        return existe("select exists(select 1 from categoria_servico where id = ? and unidade_id = ?)",
                categoriaId, unidadeId);
    }

    /** Todas as categorias da filial, inclusive inativas, em ordem alfabetica. */
    public List<Categoria> categoriasDaFilial(long unidadeId) {
        return jdbc.query("select id, nome from categoria_servico where unidade_id = ? order by lower(nome), id",
                (r, n) -> new Categoria(r.getLong("id"), r.getString("nome")), unidadeId);
    }

    /** Uma linha por dia, hora, profissional e servico com algum atendimento no recorte. */
    public List<Celula> celulas(Recorte recorte, Instant agora) {
        String sql = "select cast(a.inicio as date) as dia, cast(extract(hour from a.inicio) as integer) as hora,"
                + " p.id as profissional_id, p.nome as profissional_nome, s.id as servico_id, s.nome as servico_nome,"
                + " coalesce(cat.id, " + SEM_CATEGORIA + ") as categoria_id,"
                + " coalesce(cat.nome, 'Sem categoria') as categoria_nome, " + CONTAGENS + ATENDIMENTOS_DO_RECORTE
                + " group by 1, 2, 3, 4, 5, 6, 7, 8 order by 1, 2, 4, 3, 6, 5";
        return jdbc.query(sql, (r, n) -> new Celula(r.getObject("dia", LocalDate.class), r.getInt("hora"),
                        r.getLong("profissional_id"), r.getString("profissional_nome"),
                        r.getLong("servico_id"), r.getString("servico_nome"),
                        r.getLong("categoria_id"), r.getString("categoria_nome"), indicadores(r)),
                parametros(agora, recorte));
    }

    /**
     * Clientes com pelo menos {@code minimoFaltas} faltas no recorte, mais
     * faltosos primeiro. Devolve ate {@code limite} itens.
     */
    public List<ClienteComFaltas> clientesComFaltas(Recorte recorte, Instant agora, int minimoFaltas, int limite) {
        String sql = "select c.id as cliente_id, c.nome, coalesce(c.telefone_contato, conta.telefone_contato) as telefone, "
                + CONTAGENS + ", max(a.inicio) filter (where a.status = 'NAO_COMPARECEU') as ultima_falta "
                + ATENDIMENTOS_DO_RECORTE
                + " group by c.id, c.nome, c.telefone_contato, conta.telefone_contato"
                + " having count(*) filter (where a.status = 'NAO_COMPARECEU') >= ?"
                + " order by faltas desc, ultima_falta desc, c.nome, c.id limit ?";
        Object[] base = parametros(agora, recorte);
        Object[] todos = java.util.Arrays.copyOf(base, base.length + 2);
        todos[base.length] = minimoFaltas;
        todos[base.length + 1] = limite;
        return jdbc.query(sql, (r, n) -> new ClienteComFaltas(r.getLong("cliente_id"), r.getString("nome"),
                r.getString("telefone"), r.getLong("faltas"), r.getLong("realizados"), r.getLong("pendentes"),
                r.getObject("ultima_falta", LocalDateTime.class)), todos);
    }

    /** Nome do cliente se ele tem algum atendimento na filial; vazio caso contrario. */
    public Optional<String> nomeDoClienteNaFilial(long clienteId, long unidadeId) {
        return jdbc.query("""
                select c.nome from cliente c where c.id = ? and exists (
                  select 1 from atendimento a join profissional p on p.id = a.profissional_id
                  where a.cliente_id = c.id and p.unidade_id = ?)
                """, (r, n) -> r.getString(1), clienteId, unidadeId).stream().findFirst();
    }

    /** Faltas do cliente no recorte, da mais recente para a mais antiga. */
    public List<FaltaDoCliente> faltasDoCliente(Recorte recorte, long clienteId) {
        String sql = "select a.id, a.inicio, coalesce(a.servico_nome, s.nome) as servico, p.nome as profissional,"
                + " a.registrado_em, a.observacao " + ATENDIMENTOS_DO_RECORTE
                + " and a.cliente_id = ? and a.status = 'NAO_COMPARECEU' order by a.inicio desc, a.id desc";
        Object[] filtro = filtro(recorte);
        Object[] todos = java.util.Arrays.copyOf(filtro, filtro.length + 1);
        todos[filtro.length] = clienteId;
        return jdbc.query(sql, (r, n) -> new FaltaDoCliente(r.getLong("id"),
                r.getObject("inicio", LocalDateTime.class), r.getString("servico"), r.getString("profissional"),
                r.getTimestamp("registrado_em").toInstant(), r.getString("observacao")), todos);
    }

    /**
     * Para cada cliente com falta no recorte, olha a ultima falta e procura, na
     * mesma filial e depois dela, um atendimento realizado (voltou) ou marcado
     * (reagendou). Agrupa pelo profissional da ultima falta.
     */
    public List<RetornoPorProfissional> retornoDepoisDaFalta(Recorte recorte) {
        String depoisDaFalta = """
                exists (select 1 from atendimento b join profissional pb on pb.id = b.profissional_id
                  where b.cliente_id = ultima.cliente_id and pb.unidade_id = ? and b.inicio > ultima.inicio
                    and b.status in (%s))
                """;
        String voltou = depoisDaFalta.formatted("'REALIZADO'");
        String marcou = depoisDaFalta.formatted("'AGENDADO','CONFIRMADO'");
        String sql = "with faltas as (select a.cliente_id, a.inicio, p.id as profissional_id,"
                + " p.nome as profissional_nome, row_number() over (partition by a.cliente_id"
                + " order by a.inicio desc, a.id desc) as ordem " + ATENDIMENTOS_DO_RECORTE
                + " and a.status = 'NAO_COMPARECEU'), ultima as (select * from faltas where ordem = 1)"
                + " select profissional_id, profissional_nome, count(*) as clientes,"
                + " count(*) filter (where " + voltou + ") as voltaram,"
                + " count(*) filter (where not " + voltou + " and " + marcou + ") as reagendaram"
                + " from ultima group by profissional_id, profissional_nome"
                + " order by lower(profissional_nome), profissional_id";
        Object[] filtro = filtro(recorte);
        Object[] todos = java.util.Arrays.copyOf(filtro, filtro.length + 3);
        java.util.Arrays.fill(todos, filtro.length, todos.length, recorte.unidadeId());
        return jdbc.query(sql, (r, n) -> new RetornoPorProfissional(r.getLong("profissional_id"),
                r.getString("profissional_nome"), RetornoDepoisDaFalta.de(r.getLong("clientes"),
                        r.getLong("voltaram"), r.getLong("reagendaram"))), todos);
    }

    private static Indicadores indicadores(java.sql.ResultSet r) throws java.sql.SQLException {
        return Indicadores.de(r.getLong("realizados"), r.getLong("faltas"), r.getLong("pendentes"),
                r.getLong("futuros"), r.getLong("cancelados"));
    }

    /** Agora duas vezes (pendentes e futuros), depois a filial, o periodo e os filtros. */
    private static Object[] parametros(Instant agora, Recorte recorte) {
        OffsetDateTime utc = agora.atOffset(ZoneOffset.UTC);
        Object[] filtro = filtro(recorte);
        Object[] todos = new Object[filtro.length + 2];
        todos[0] = utc;
        todos[1] = utc;
        System.arraycopy(filtro, 0, todos, 2, filtro.length);
        return todos;
    }

    /** Parametros de {@link #ATENDIMENTOS_DO_RECORTE}: filial, periodo e filtros. */
    private static Object[] filtro(Recorte recorte) {
        return new Object[] {recorte.unidadeId(),
                recorte.periodo().de().atStartOfDay(), recorte.periodo().ate().plusDays(1).atStartOfDay(),
                recorte.servicoId(), recorte.servicoId(), recorte.profissionalId(), recorte.profissionalId(),
                recorte.categoriaId(), recorte.categoriaId()};
    }

    private boolean existe(String sql, Object... parametros) {
        return Boolean.TRUE.equals(jdbc.queryForObject(sql, Boolean.class, parametros));
    }
}
