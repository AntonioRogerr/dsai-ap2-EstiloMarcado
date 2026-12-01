package br.ufpa.dsai.estilomarcado.fidelidade;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.fidelidade.ImpactoDaProposta.Realizado;
import br.ufpa.dsai.estilomarcado.fidelidade.ImpactoDaProposta.Resultado;

/**
 * Quanto uma proposta mudaria a pontuacao dos atendimentos realizados de um
 * periodo em todas as filiais do estabelecimento. Nao grava nada.
 */
@Service
public class ImpactoService {

    static final int MAXIMO_DIAS = 92;

    private final AcessoAoPrograma acesso;
    private final CatalogoDoPrograma catalogo;
    private final VersaoDeRegraRepository versoes;
    private final JdbcTemplate jdbc;

    public ImpactoService(AcessoAoPrograma acesso, CatalogoDoPrograma catalogo, VersaoDeRegraRepository versoes,
                          JdbcTemplate jdbc) {
        this.acesso = acesso;
        this.catalogo = catalogo;
        this.versoes = versoes;
        this.jdbc = jdbc;
    }

    /** Periodo em datas locais, de ate 92 dias, e a proposta a comparar. */
    public record Pedido(LocalDate de, LocalDate ate, PropostaDeRegra proposta) {}

    @Transactional(readOnly = true)
    public Resultado impacto(Long estabelecimentoId, Pedido pedido) {
        acesso.exigirEquipe(estabelecimentoId);
        if (pedido == null || pedido.proposta() == null) {
            throw new IllegalArgumentException("proposta obrigatoria");
        }
        validarPeriodo(pedido.de(), pedido.ate());
        RegraDeFidelidade proposta = ValidacaoDaProposta.regra(pedido.proposta());
        proposta.bonus().forEach(bonus -> catalogo.alvo(estabelecimentoId, bonus));

        List<VersaoDeRegra> todas = versoes.findByEstabelecimentoIdOrderByNumeroDesc(estabelecimentoId);
        LinhaDoTempo linha = new LinhaDoTempo(todas.stream().map(VersaoDeRegra::marco).toList());
        Map<Integer, RegraDeFidelidade> regras = todas.stream()
                .collect(Collectors.toMap(VersaoDeRegra::getNumero, VersaoDeRegra::regra));
        return ImpactoDaProposta.calcular(pedido.de(), pedido.ate(),
                realizados(estabelecimentoId, pedido.de(), pedido.ate()),
                instante -> linha.vigenteEm(instante).map(marco -> regras.get(marco.numero())).orElse(null),
                proposta);
    }

    /** Realizados de todas as filiais cujo inicio local cai no periodo, em ordem de inicio. */
    List<Realizado> realizados(Long estabelecimentoId, LocalDate de, LocalDate ate) {
        return jdbc.query("""
                select a.id, u.nome, a.servico_id, a.servico_nome, a.preco_acordado, a.inicio,
                       a.fuso_horario_agendamento, s.categoria_id
                  from atendimento a
                  join servico s on s.id = a.servico_id
                  join profissional p on p.id = a.profissional_id
                  join unidade u on u.id = p.unidade_id
                 where u.estabelecimento_id = ? and a.status = 'REALIZADO'
                   and a.inicio >= ? and a.inicio < ?
                 order by a.inicio, a.id
                """, (rs, linha) -> {
                    LocalDateTime inicio = rs.getTimestamp(6).toLocalDateTime();
                    return new Realizado(rs.getLong(1), rs.getString(2), rs.getLong(3), rs.getString(4),
                            rs.getBigDecimal(5), inicio.toLocalDate(),
                            inicio.atZone(ZoneId.of(rs.getString(7))).toInstant(), rs.getObject(8, Long.class));
                }, estabelecimentoId, de.atStartOfDay(), ate.plusDays(1).atStartOfDay());
    }

    /** Periodo em datas locais de ate 92 dias, com {@code de <= ate}; senao, 400. */
    public static void validarPeriodo(LocalDate de, LocalDate ate) {
        if (de == null || ate == null || de.isAfter(ate)
                || ChronoUnit.DAYS.between(de, ate) >= MAXIMO_DIAS) {
            throw new IllegalArgumentException("periodo de ate " + MAXIMO_DIAS + " dias obrigatorio");
        }
    }
}
