package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.fidelidade.AcessoAoPrograma;
import br.ufpa.dsai.estilomarcado.fidelidade.ImpactoService;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Origem;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.PainelDePontos.Lancado;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.PainelDePontos.MaiorSaldo;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.PainelDePontos.Situacao;

/**
 * Painel de pontos do estabelecimento para a equipe: o movimento de um
 * periodo, por dia local da filial principal, e a situacao de agora das
 * carteiras. Nao grava nada.
 */
@Service
public class PainelDePontosService {

    static final int MAIORES_SALDOS = 5;
    static final String FUSO_PADRAO = "America/Sao_Paulo";

    private final AcessoAoPrograma acesso;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public PainelDePontosService(AcessoAoPrograma acesso, JdbcTemplate jdbc, Clock clock) {
        this.acesso = acesso;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PainelDePontos.Resultado painel(Long estabelecimentoId, LocalDate de, LocalDate ate) {
        acesso.exigirEquipe(estabelecimentoId);
        ImpactoService.validarPeriodo(de, ate);
        String fuso = fusoDaPrincipal(estabelecimentoId);
        ZoneId zona = ZoneId.of(fuso);
        List<Lancado> lancados = lancados(estabelecimentoId, PainelDePontos.limites(de, ate, zona));
        return new PainelDePontos.Resultado(de, ate, fuso, PainelDePontos.somar(lancados),
                PainelDePontos.porDia(de, ate, zona, lancados), situacao(estabelecimentoId));
    }

    /** Fuso da filial principal; sem principal, o fuso padrao das filiais. */
    String fusoDaPrincipal(Long estabelecimentoId) {
        List<String> fusos = jdbc.queryForList("""
                select fuso_horario from unidade where estabelecimento_id = ? order by principal desc, id limit 1
                """, String.class, estabelecimentoId);
        return fusos.isEmpty() ? FUSO_PADRAO : fusos.get(0);
    }

    private List<Lancado> lancados(Long estabelecimentoId, Instant[] limites) {
        return jdbc.query("""
                select l.tipo, l.origem, l.pontos, l.ocorrido_em, l.atendimento_id
                  from lancamento_pontos l join carteira_pontos c on c.id = l.carteira_id
                 where c.estabelecimento_id = ? and l.ocorrido_em >= ? and l.ocorrido_em < ?
                 order by l.ocorrido_em, l.id
                """, (rs, linha) -> new Lancado(Tipo.valueOf(rs.getString(1)), Origem.valueOf(rs.getString(2)),
                        rs.getLong(3), rs.getTimestamp(4).toInstant(), rs.getObject(5, Long.class)),
                estabelecimentoId, Timestamp.from(limites[0]), Timestamp.from(limites[1]));
    }

    private Situacao situacao(Long estabelecimentoId) {
        Instant aviso = clock.instant().plus(Duration.ofDays(ExtratoDePontos.DIAS_DO_AVISO));
        long[] saldos = jdbc.queryForObject("""
                select coalesce(sum(saldo) filter (where saldo > 0), 0), coalesce(sum(saldo) filter (where saldo < 0), 0),
                       count(*), count(*) filter (where saldo > 0)
                  from carteira_pontos where estabelecimento_id = ?
                """, (rs, linha) -> new long[] {rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4)},
                estabelecimentoId);
        long vencendo = jdbc.queryForObject("""
                select coalesce(sum(l.restante), 0) from lote_pontos l join carteira_pontos c on c.id = l.carteira_id
                 where c.estabelecimento_id = ? and l.restante > 0 and l.vence_em <= ?
                """, Long.class, estabelecimentoId, Timestamp.from(aviso));
        List<MaiorSaldo> maiores = jdbc.query("""
                select cl.id, cl.nome, c.saldo from carteira_pontos c join cliente cl on cl.id = c.cliente_id
                 where c.estabelecimento_id = ? and c.saldo > 0
                 order by c.saldo desc, cl.nome, cl.id limit ?
                """, (rs, linha) -> new MaiorSaldo(rs.getLong(1), rs.getString(2), rs.getLong(3)),
                estabelecimentoId, MAIORES_SALDOS);
        return new Situacao(saldos[0], saldos[1], saldos[2], saldos[3], vencendo, maiores);
    }
}
