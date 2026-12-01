package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.fidelidade.AcessoAoPrograma;
import br.ufpa.dsai.estilomarcado.fidelidade.ImpactoService;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.CsvDeLancamentos.Linha;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Origem;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo;

/** Extrato de um cliente e lancamentos de um periodo em CSV, para a equipe. */
@Service
public class ExportacaoDeLancamentos {

    /** Nome sugerido do arquivo e o conteudo. */
    public record Arquivo(String nome, String conteudo) {}

    private static final String LANCAMENTOS = """
            select l.ocorrido_em, cl.nome, l.tipo, l.origem, l.pontos, l.saldo_apos, a.servico_nome, a.inicio,
                   a.fuso_horario_agendamento, v.numero, lo.vence_em, u.nome, l.motivo
              from lancamento_pontos l
              join carteira_pontos c on c.id = l.carteira_id
              join cliente cl on cl.id = c.cliente_id
              left join atendimento a on a.id = l.atendimento_id
              left join regra_fidelidade_versao v on v.id = l.versao_regra_id
              left join lote_pontos lo on lo.credito_id = l.id
              left join usuario u on u.id = l.autor_id
             where c.estabelecimento_id = ?
            """;

    private final AcessoAoPrograma acesso;
    private final CarteirasDaEquipeService carteiras;
    private final PainelDePontosService painel;
    private final JdbcTemplate jdbc;

    public ExportacaoDeLancamentos(AcessoAoPrograma acesso, CarteirasDaEquipeService carteiras,
                                   PainelDePontosService painel, JdbcTemplate jdbc) {
        this.acesso = acesso;
        this.carteiras = carteiras;
        this.painel = painel;
        this.jdbc = jdbc;
    }

    /** Todos os lancamentos da carteira do cliente, do mais antigo para o mais novo. */
    @Transactional(readOnly = true)
    public Arquivo extratoDoCliente(Long estabelecimentoId, Long clienteId) {
        carteiras.carteira(estabelecimentoId, clienteId);
        List<Linha> linhas = jdbc.query(LANCAMENTOS + " and c.cliente_id = ? order by l.id",
                (rs, n) -> linha(rs), estabelecimentoId, clienteId);
        return new Arquivo("extrato-cliente-" + clienteId + ".csv", CsvDeLancamentos.gerar(linhas, fuso(estabelecimentoId)));
    }

    /** Lancamentos de todas as carteiras no periodo, em dias locais da filial principal. */
    @Transactional(readOnly = true)
    public Arquivo lancamentosDoPeriodo(Long estabelecimentoId, LocalDate de, LocalDate ate) {
        acesso.exigirEquipe(estabelecimentoId);
        ImpactoService.validarPeriodo(de, ate);
        ZoneId fuso = fuso(estabelecimentoId);
        Instant[] limites = PainelDePontos.limites(de, ate, fuso);
        List<Linha> linhas = jdbc.query(LANCAMENTOS + " and l.ocorrido_em >= ? and l.ocorrido_em < ? order by l.id",
                (rs, n) -> linha(rs), estabelecimentoId, Timestamp.from(limites[0]), Timestamp.from(limites[1]));
        return new Arquivo("lancamentos-" + de + "-a-" + ate + ".csv", CsvDeLancamentos.gerar(linhas, fuso));
    }

    private ZoneId fuso(Long estabelecimentoId) {
        return ZoneId.of(painel.fusoDaPrincipal(estabelecimentoId));
    }

    private static Linha linha(java.sql.ResultSet rs) throws java.sql.SQLException {
        Timestamp inicio = rs.getTimestamp(8);
        Timestamp vence = rs.getTimestamp(11);
        return new Linha(rs.getTimestamp(1).toInstant(), rs.getString(2), Tipo.valueOf(rs.getString(3)),
                Origem.valueOf(rs.getString(4)), rs.getLong(5), rs.getLong(6), rs.getString(7),
                inicio == null ? null : inicio.toLocalDateTime().atZone(ZoneId.of(rs.getString(9))).toInstant(),
                rs.getObject(10, Integer.class), vence == null ? null : vence.toInstant(), rs.getString(12),
                rs.getString(13));
    }
}
