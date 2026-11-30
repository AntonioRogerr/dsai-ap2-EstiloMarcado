package br.ufpa.dsai.estilomarcado.fidelidade;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionTemplate;

import br.ufpa.dsai.estilomarcado.regressao.CenarioDeAgenda;

/** Restricoes da V102 no banco real e o mapeamento das entidades. */
class MigracaoRegrasDeFidelidadeTest extends CenarioDeAgenda {

    private static final String VERSAO = """
            insert into regra_fidelidade_versao(estabelecimento_id, numero, programa_ativo, pontos_por_atendimento,
                pontos_por_faixa, valor_da_faixa, limite_por_atendimento, vigente_desde, criada_por)
            values (?, ?, ?, ?, ?, ?, ?, ?::timestamptz, ?)
            """;

    @Autowired VersaoDeRegraRepository versoes;
    @Autowired TransactionTemplate transacao;

    Equipe centro;
    long estabelecimento;
    long admin;

    @BeforeEach
    void montar() {
        centro = equipe("Centro");
        estabelecimento = centro.unidade().getEstabelecimento().getId();
        admin = centro.admin().getId();
    }

    @Test
    void aceitaVersaoCompletaEPausa() {
        jdbc.update(VERSAO, estabelecimento, 1, true, 10, 1, new BigDecimal("10.00"), 200,
                "2026-10-01T12:00:00Z", admin);
        jdbc.update(VERSAO, estabelecimento, 2, false, 0, 0, null, null, "2026-11-01T12:00:00Z", admin);
        assertEquals(2, contar("select count(*) from regra_fidelidade_versao"));
    }

    @Test
    void faixaSemValorEValorSemFaixaSaoRecusados() {
        assertRecusa(VERSAO, estabelecimento, 1, true, 10, 1, null, null, "2026-10-01T12:00:00Z", admin);
        assertRecusa(VERSAO, estabelecimento, 1, true, 10, 0, new BigDecimal("10.00"), null,
                "2026-10-01T12:00:00Z", admin);
        assertRecusa(VERSAO, estabelecimento, 1, true, 10, 1, BigDecimal.ZERO, null, "2026-10-01T12:00:00Z", admin);
    }

    @Test
    void pontosForaDosLimitesSaoRecusados() {
        assertRecusa(VERSAO, estabelecimento, 1, true, -1, 0, null, null, "2026-10-01T12:00:00Z", admin);
        assertRecusa(VERSAO, estabelecimento, 1, true, 10001, 0, null, null, "2026-10-01T12:00:00Z", admin);
        assertRecusa(VERSAO, estabelecimento, 1, true, 10, 10001, new BigDecimal("1.00"), null,
                "2026-10-01T12:00:00Z", admin);
        assertRecusa(VERSAO, estabelecimento, 1, true, 10, 0, null, 0, "2026-10-01T12:00:00Z", admin);
        assertRecusa(VERSAO, estabelecimento, 0, true, 10, 0, null, null, "2026-10-01T12:00:00Z", admin);
    }

    @Test
    void pausaNaoPodeDarPontos() {
        assertRecusa(VERSAO, estabelecimento, 1, false, 10, 0, null, null, "2026-10-01T12:00:00Z", admin);
        assertRecusa(VERSAO, estabelecimento, 1, false, 0, 1, new BigDecimal("5.00"), null,
                "2026-10-01T12:00:00Z", admin);
        assertRecusa(VERSAO, estabelecimento, 1, false, 0, 0, null, 50, "2026-10-01T12:00:00Z", admin);
    }

    @Test
    void numeroEInicioNaoRepetemMasVersaoCanceladaLiberaOInicio() {
        jdbc.update(VERSAO, estabelecimento, 1, true, 10, 0, null, null, "2026-10-01T12:00:00Z", admin);
        assertRecusa(VERSAO, estabelecimento, 1, true, 5, 0, null, null, "2026-10-02T12:00:00Z", admin);
        assertRecusa(VERSAO, estabelecimento, 2, true, 5, 0, null, null, "2026-10-01T12:00:00Z", admin);
        jdbc.update("update regra_fidelidade_versao set cancelada_em = now(), cancelada_por = ?", admin);
        jdbc.update(VERSAO, estabelecimento, 2, true, 5, 0, null, null, "2026-10-01T12:00:00Z", admin);
        assertEquals(2, contar("select count(*) from regra_fidelidade_versao"));
    }

    @Test
    void cancelamentoPrecisaDeQuemEQuando() {
        jdbc.update(VERSAO, estabelecimento, 1, true, 10, 0, null, null, "2026-10-01T12:00:00Z", admin);
        assertRecusa("update regra_fidelidade_versao set cancelada_em = now()");
        assertRecusa("update regra_fidelidade_versao set cancelada_por = ?", admin);
    }

    @Test
    void bonusRepetidoParaOMesmoAlvoERecusado() {
        jdbc.update(VERSAO, estabelecimento, 1, true, 10, 0, null, null, "2026-10-01T12:00:00Z", admin);
        long versao = jdbc.queryForObject("select id from regra_fidelidade_versao", Long.class);
        long corte = centro.corte().getId();
        long degrade = jdbc.queryForObject("""
                insert into variacao_servico(servico_id, nome, preco, duracao_minutos)
                values (?, 'Degrade', 60, 40) returning id""", Long.class, corte);
        String bonus = """
                insert into regra_fidelidade_bonus(versao_id, servico_id, variacao_id, servico_nome, variacao_nome, pontos)
                values (?, ?, ?, ?, ?, ?)""";
        jdbc.update(bonus, versao, corte, null, "Corte", null, 5);
        jdbc.update(bonus, versao, corte, degrade, "Corte", "Degrade", 15);
        assertRecusa(bonus, versao, corte, null, "Corte", null, 7);
        assertRecusa(bonus, versao, corte, degrade, "Corte", "Degrade", 7);
        assertRecusa(bonus, versao, corte, degrade, "Corte", null, 7);
        assertRecusa(bonus, versao, corte, null, "Corte", null, 0);
    }

    @Test
    void entidadeGravaERecuperaARegraComBonusEVigencia() {
        Long id = transacao.execute(status -> {
            var versao = new VersaoDeRegra(centro.unidade().getEstabelecimento(), 1,
                    new RegraDeFidelidade(true, 10, 2, new BigDecimal("25.00"), 100,
                            List.of(new RegraDeFidelidade.Bonus(centro.corte().getId(), null, 5))),
                    Instant.parse("2026-10-01T12:00:00Z"), "lancamento", centro.admin(), AGORA);
            versao.adicionarBonus(new CatalogoDoPrograma.Alvo(centro.corte().getId(), "Corte", null, null), 5);
            return versoes.save(versao).getId();
        });
        transacao.executeWithoutResult(status -> {
            VersaoDeRegra lida = versoes.findById(id).orElseThrow();
            assertEquals(new RegraDeFidelidade(true, 10, 2, new BigDecimal("25.00"), 100,
                    List.of(new RegraDeFidelidade.Bonus(centro.corte().getId(), null, 5))), lida.regra());
            assertEquals("Corte", lida.getBonus().get(0).getServicoNome());
            assertFalse(lida.isCancelada());
            assertEquals(id, versoes.vigenteEm(estabelecimento, Instant.parse("2026-10-01T12:00:00Z"))
                    .orElseThrow().getId());
            assertTrue(versoes.vigenteEm(estabelecimento, Instant.parse("2026-10-01T11:59:59Z")).isEmpty());
            assertEquals(1, versoes.ultimoNumero(estabelecimento));
        });
    }

    private void assertRecusa(String sql, Object... parametros) {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, parametros));
    }
}
