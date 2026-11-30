package br.ufpa.dsai.estilomarcado.catalogo.repository;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import br.ufpa.dsai.estilomarcado.estabelecimento.repository.FilialDescobertaRepository;

/**
 * Le o catalogo agendavel de uma filial numa consulta: servicos ativos com
 * profissional ativo, a categoria ativa de cada um e as variacoes ativas.
 *
 * <p>O termo chega normalizado (sem acentos, minusculo) e e comparado com
 * {@code unaccent(lower(...))}. Se a categoria ou o servico casarem, vem o
 * servico com todas as variacoes ativas; se so variacoes casarem, vem o
 * servico apenas com elas.</p>
 */
@Repository
public class CatalogoPublicoRepository {

    private static final String CASA_CATEGORIA =
            "(c.id is not null and strpos(unaccent(lower(c.nome)), :busca) > 0)";
    private static final String CASA_SERVICO = "strpos(unaccent(lower(s.nome)), :busca) > 0";
    private static final String CASA_VARIACAO = "strpos(unaccent(lower(v.nome)), :busca) > 0";

    /**
     * Servico (alias {@code s}, com a categoria ativa em {@code c}) cuja
     * categoria, nome ou alguma variacao ativa casa com {@code :busca}. Usado
     * aqui e na descoberta de filiais, para as duas buscas seguirem a mesma regra.
     */
    public static final String SERVICO_CASA_BUSCA = "(" + CASA_CATEGORIA + " or " + CASA_SERVICO
            + " or exists (select 1 from variacao_servico vb where vb.servico_id = s.id and vb.ativa = true"
            + " and strpos(unaccent(lower(vb.nome)), :busca) > 0))";

    /**
     * Junta ao servico {@code s} as colunas {@code faixa.preco_minimo} e
     * {@code faixa.preco_maximo}: o menor e o maior preco efetivo entre os
     * profissionais ativos habilitados nele (o do profissional, ou o do servico).
     * Usado aqui e na descoberta de filiais.
     */
    public static final String FAIXA_DE_PRECO = "cross join lateral ("
            + "select min(coalesce(cp.preco, s.preco)) as preco_minimo, max(coalesce(cp.preco, s.preco)) as preco_maximo"
            + " from servico_profissional spf"
            + " join profissional pf on pf.id = spf.profissional_id and pf.ativo = true and pf.unidade_id = s.unidade_id"
            + " left join condicao_profissional_servico cp on cp.servico_id = s.id and cp.profissional_id = pf.id"
            + " where spf.servico_id = s.id) faixa";

    private static final String CONSULTA = """
            select c.id as categoria_id, c.nome as categoria_nome, c.descricao as categoria_descricao,
                   s.id as servico_id, s.nome as servico_nome, s.descricao as servico_descricao,
                   s.preco as servico_preco, s.duracao_minutos as servico_duracao,
                   faixa.preco_minimo as servico_preco_minimo, faixa.preco_maximo as servico_preco_maximo,
                   v.id as variacao_id, v.nome as variacao_nome, v.descricao as variacao_descricao,
                   v.preco as variacao_preco, v.duracao_minutos as variacao_duracao,
                   v.indicado_para as variacao_indicado_para, v.manutencao as variacao_manutencao,
                   fv.id as capa_id, fv.texto_alternativo as capa_texto
              from servico s
              %6$s
              left join categoria_servico c on c.id = s.categoria_id and c.ativa = true
              left join variacao_servico v on v.servico_id = s.id and v.ativa = true
                   and (:busca = '' or %1$s or %2$s or %3$s)
              left join foto_variacao fv on fv.variacao_id = v.id and fv.capa = true
             where s.unidade_id = :unidade and s.ativo = true and %4$s
               and (:busca = '' or %5$s)
             order by c.ordem, unaccent(lower(c.nome)), c.id, unaccent(lower(s.nome)), s.id,
                      v.ordem, unaccent(lower(v.nome)), v.id
            """.formatted(CASA_CATEGORIA, CASA_SERVICO, CASA_VARIACAO,
            FilialDescobertaRepository.SERVICO_AGENDAVEL, SERVICO_CASA_BUSCA, FAIXA_DE_PRECO);

    private final NamedParameterJdbcTemplate jdbc;

    public CatalogoPublicoRepository(JdbcTemplate jdbc) {
        this.jdbc = new NamedParameterJdbcTemplate(jdbc);
    }

    /** Uma linha por variacao, ou uma linha com variacao nula para servico sem variacoes visiveis. */
    public List<Linha> consultar(Long unidadeId, String buscaNormalizada) {
        var parametros = new MapSqlParameterSource("unidade", unidadeId).addValue("busca", buscaNormalizada);
        return jdbc.query(CONSULTA, parametros, (rs, numero) -> new Linha(
                rs.getObject("categoria_id", Long.class), rs.getString("categoria_nome"),
                rs.getString("categoria_descricao"),
                rs.getLong("servico_id"), rs.getString("servico_nome"), rs.getString("servico_descricao"),
                rs.getBigDecimal("servico_preco"), rs.getInt("servico_duracao"),
                rs.getBigDecimal("servico_preco_minimo"), rs.getBigDecimal("servico_preco_maximo"),
                rs.getObject("variacao_id", Long.class), rs.getString("variacao_nome"),
                rs.getString("variacao_descricao"), rs.getBigDecimal("variacao_preco"),
                rs.getObject("variacao_duracao", Integer.class), rs.getString("variacao_indicado_para"),
                rs.getString("variacao_manutencao"), rs.getObject("capa_id", Long.class),
                rs.getString("capa_texto")));
    }

    public record Linha(Long categoriaId, String categoriaNome, String categoriaDescricao,
                        long servicoId, String servicoNome, String servicoDescricao,
                        BigDecimal servicoPreco, int servicoDuracao,
                        BigDecimal servicoPrecoMinimo, BigDecimal servicoPrecoMaximo,
                        Long variacaoId, String variacaoNome, String variacaoDescricao,
                        BigDecimal variacaoPreco, Integer variacaoDuracao,
                        String variacaoIndicadoPara, String variacaoManutencao,
                        Long capaId, String capaTextoAlternativo) {
    }
}
