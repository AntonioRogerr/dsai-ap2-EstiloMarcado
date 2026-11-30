package br.ufpa.dsai.estilomarcado.estabelecimento.repository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import br.ufpa.dsai.estilomarcado.catalogo.repository.CatalogoPublicoRepository;

@Repository
public class FilialDescobertaRepository {
    private static final String CODIGO_SERVICO =
            "trim(both '-' from regexp_replace(unaccent(lower(s.nome)), '[^a-z0-9]+', '-', 'g'))";
    /** Condicao SQL (alias {@code s}) de servico com profissional ativo da mesma filial. */
    public static final String SERVICO_AGENDAVEL = """
            exists (select 1 from servico_profissional sp
                     join profissional p on p.id = sp.profissional_id
                    where sp.servico_id = s.id and p.ativo = true
                      and p.unidade_id = s.unidade_id)
            """;
    /** Servico agendavel da filial {@code u} cuja categoria, nome ou variacao casa com a busca. */
    private static final String ITEM_DO_CATALOGO_CASA = """
            select 1 from servico s
              left join categoria_servico c on c.id = s.categoria_id and c.ativa = true
             where s.unidade_id = u.id and s.ativo = true and %s and %s
            """.formatted(SERVICO_AGENDAVEL, CatalogoPublicoRepository.SERVICO_CASA_BUSCA);
    private static final String FILTRO = ("""
            from unidade u
            join estabelecimento e on e.id = u.estabelecimento_id
            where u.ativa = true
              and exists (select 1 from servico s
                           where s.unidade_id = u.id and s.ativo = true
                             and %s)
              and (:busca = '' or strpos(unaccent(lower(e.nome)), :busca) > 0
                                or strpos(unaccent(lower(u.nome)), :busca) > 0
                                or exists (%s))
              and (:semServicos or exists
                    (select 1 from servico s
                      where s.unidade_id = u.id and s.ativo = true
                        and %s and %s in (:servicos)))
            """).formatted(SERVICO_AGENDAVEL, ITEM_DO_CATALOGO_CASA, SERVICO_AGENDAVEL, CODIGO_SERVICO);

    private final NamedParameterJdbcTemplate jdbc;

    public FilialDescobertaRepository(JdbcTemplate jdbc) {
        this.jdbc = new NamedParameterJdbcTemplate(jdbc);
    }

    public long contar(String busca, List<String> servicos) {
        Long total = jdbc.queryForObject("select count(*) " + FILTRO,
                filtros(busca, servicos), Long.class);
        return total == null ? 0 : total;
    }

    public List<FilialBasica> listar(String busca, List<String> servicos, int pagina, int tamanho) {
        var parametros = filtros(busca, servicos)
                .addValue("limite", tamanho).addValue("deslocamento", (pagina - 1) * tamanho);
        return jdbc.query("""
                select u.id, u.nome, e.nome as estabelecimento, u.endereco
                """ + FILTRO + """
                order by unaccent(lower(e.nome)), unaccent(lower(u.nome)), u.id
                limit :limite offset :deslocamento
                """, parametros, (rs, numero) -> new FilialBasica(
                rs.getLong("id"), rs.getString("nome"), rs.getString("estabelecimento"),
                rs.getString("endereco")));
    }

    public Map<Long, List<ServicoBasico>> servicos(List<Long> unidades) {
        Map<Long, List<ServicoBasico>> porUnidade = new LinkedHashMap<>();
        if (unidades.isEmpty()) { return porUnidade; }
        var parametros = new MapSqlParameterSource("unidades", unidades);
        jdbc.query(("""
                select s.unidade_id, %s as codigo, s.nome, min(faixa.preco_minimo) as preco_minimo,
                       max(faixa.preco_maximo) as preco_maximo
                  from servico s
                  %s
                 where s.unidade_id in (:unidades) and s.ativo = true and %s
                 group by s.unidade_id, %s, s.nome
                 order by s.unidade_id, %s, s.nome, min(s.id)
                """).formatted(CODIGO_SERVICO, CatalogoPublicoRepository.FAIXA_DE_PRECO, SERVICO_AGENDAVEL,
                CODIGO_SERVICO, CODIGO_SERVICO),
                parametros, rs -> {
                    long unidadeId = rs.getLong("unidade_id");
                    porUnidade.computeIfAbsent(unidadeId, ignorado -> new ArrayList<>())
                            .add(new ServicoBasico(rs.getString("codigo"), rs.getString("nome"),
                                    rs.getBigDecimal("preco_minimo"), rs.getBigDecimal("preco_maximo")));
                });
        return porUnidade;
    }

    /**
     * Itens do catalogo que casaram com a busca, por filial: a categoria
     * ("Cabelo"), o servico ("Corte") ou a variacao ("Corte · Degradê"),
     * sem repeticao e em ordem alfabetica. Sem termo, nao ha correspondencias.
     */
    public Map<Long, List<String>> correspondencias(List<Long> unidades, String busca) {
        Map<Long, List<String>> porUnidade = new LinkedHashMap<>();
        if (unidades.isEmpty() || busca.isEmpty()) { return porUnidade; }
        var parametros = new MapSqlParameterSource("unidades", unidades).addValue("busca", busca);
        jdbc.query(("""
                select unidade_id, texto from (
                    select distinct s.unidade_id, rotulo.texto
                      from servico s
                      left join categoria_servico c on c.id = s.categoria_id and c.ativa = true
                      left join variacao_servico v on v.servico_id = s.id and v.ativa = true
                     cross join lateral (values
                           (case when strpos(unaccent(lower(c.nome)), :busca) > 0 then c.nome end),
                           (case when strpos(unaccent(lower(s.nome)), :busca) > 0 then s.nome end),
                           (case when strpos(unaccent(lower(v.nome)), :busca) > 0
                                 then s.nome || ' · ' || v.nome end)) as rotulo(texto)
                     where s.unidade_id in (:unidades) and s.ativo = true and %s
                       and rotulo.texto is not null) itens
                 order by unidade_id, unaccent(lower(texto)), texto
                """).formatted(SERVICO_AGENDAVEL), parametros, rs -> {
                    porUnidade.computeIfAbsent(rs.getLong("unidade_id"), ignorado -> new ArrayList<>())
                            .add(rs.getString("texto"));
                });
        return porUnidade;
    }

    public List<ServicoOpcao> opcoes() {
        return jdbc.query(("""
                select %s as codigo, min(s.nome) as nome
                  from servico s
                  join unidade u on u.id = s.unidade_id
                 where u.ativa = true and s.ativo = true and %s
                 group by %s
                 order by %s
                """).formatted(CODIGO_SERVICO, SERVICO_AGENDAVEL, CODIGO_SERVICO, CODIGO_SERVICO),
                new MapSqlParameterSource(), (rs, numero) ->
                        new ServicoOpcao(rs.getString("codigo"), rs.getString("nome")));
    }

    private MapSqlParameterSource filtros(String busca, List<String> servicos) {
        return new MapSqlParameterSource().addValue("busca", busca)
                .addValue("semServicos", servicos.isEmpty())
                .addValue("servicos", servicos.isEmpty() ? List.of("") : servicos);
    }

    public record FilialBasica(Long id, String nome, String estabelecimento, String endereco) {}
    /** Faixa de preco efetiva entre os profissionais ativos do servico. */
    public record ServicoBasico(String codigo, String nome, BigDecimal precoMinimo, BigDecimal precoMaximo) {}
    public record ServicoOpcao(String codigo, String nome) {}
}
