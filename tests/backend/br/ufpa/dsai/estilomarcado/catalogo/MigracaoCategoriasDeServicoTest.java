package br.ufpa.dsai.estilomarcado.catalogo;

import static org.junit.jupiter.api.Assertions.*;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;

/**
 * A V200 cria categorias, a V201 variacoes, a V202 e a V203 fotos e
 * recomendacoes, e a V204 as condicoes por profissional, sem mudar o
 * significado dos servicos e atendimentos que ja existiam.
 */
@Testcontainers
class MigracaoCategoriasDeServicoTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    static JdbcTemplate jdbc;

    /** Banco no estado anterior as migrations do catalogo da AP2, com um servico ja cadastrado. */
    @BeforeAll
    static void migrarComServicoLegado() {
        migrarAte(MigrationVersion.fromVersion("18"));
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()));
        jdbc.batchUpdate(
                "INSERT INTO estabelecimento(id, nome) VALUES (1, 'Salao')",
                "INSERT INTO unidade(id, nome, nome_normalizado, estabelecimento_id, principal) "
                        + "VALUES (1, 'Centro', 'centro', 1, true), (2, 'Bairro', 'bairro', 1, false)",
                "INSERT INTO servico(id, unidade_id, nome, duracao_minutos, preco) VALUES (1, 1, 'Corte', 45, 50)");
        migrarAte(MigrationVersion.LATEST);
    }

    private static void migrarAte(MigrationVersion alvo) {
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration")
                .target(alvo)
                .load()
                .migrate();
    }

    @Test
    void servicoLegadoContinuaIgualESemCategoria() {
        assertNull(jdbc.queryForObject("SELECT categoria_id FROM servico WHERE id = 1", Long.class));
        assertEquals(45, jdbc.queryForObject("SELECT duracao_minutos FROM servico WHERE id = 1", Integer.class));
    }

    @Test
    void categoriaNovaComecaAtivaNaOrdemZero() {
        jdbc.execute("INSERT INTO categoria_servico(id, unidade_id, nome) VALUES (10, 1, 'Cabelo')");
        assertEquals(Boolean.TRUE, jdbc.queryForObject(
                "SELECT ativa FROM categoria_servico WHERE id = 10", Boolean.class));
        assertEquals(0, jdbc.queryForObject("SELECT ordem FROM categoria_servico WHERE id = 10", Integer.class));
        jdbc.execute("UPDATE servico SET categoria_id = 10 WHERE id = 1");
        assertEquals(10L, jdbc.queryForObject("SELECT categoria_id FROM servico WHERE id = 1", Long.class));
        jdbc.execute("UPDATE servico SET categoria_id = NULL WHERE id = 1");
    }

    @Test
    void nomeEquivalenteNaMesmaFilialERecusadoMasOutraFilialPodeRepetir() {
        jdbc.execute("INSERT INTO categoria_servico(unidade_id, nome) VALUES (1, 'Barba')");
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.execute("INSERT INTO categoria_servico(unidade_id, nome) VALUES (1, '  BARBA ')"));
        jdbc.execute("INSERT INTO categoria_servico(unidade_id, nome) VALUES (2, 'Barba')");
    }

    @Test
    void bancoRecusaNomeCurtoEOrdemForaDoIntervalo() {
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.execute("INSERT INTO categoria_servico(unidade_id, nome) VALUES (1, ' a ')"));
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.execute("INSERT INTO categoria_servico(unidade_id, nome, ordem) VALUES (1, 'Unhas', 1000)"));
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.execute("INSERT INTO categoria_servico(unidade_id, nome, ordem) VALUES (1, 'Pele', -1)"));
    }

    @Test
    void servicoNaoApontaParaCategoriaInexistente() {
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.execute("UPDATE servico SET categoria_id = 999 WHERE id = 1"));
    }

    @Test
    void variacaoNovaComecaAtivaSemIntervaloNaOrdemZeroENaoMudaOServico() {
        jdbc.execute("INSERT INTO variacao_servico(id, servico_id, nome, preco, duracao_minutos) "
                + "VALUES (30, 1, 'Degrade', 60, 50)");
        var variacao = jdbc.queryForMap("SELECT ativa, ordem, intervalo_minutos FROM variacao_servico WHERE id = 30");
        assertEquals(Boolean.TRUE, variacao.get("ativa"));
        assertEquals(0, variacao.get("ordem"));
        assertNull(variacao.get("intervalo_minutos"));
        assertEquals(45, jdbc.queryForObject("SELECT duracao_minutos FROM servico WHERE id = 1", Integer.class));
    }

    @Test
    void nomeDeVariacaoEUnicoNoServicoSemDiferenciarMaiusculas() {
        jdbc.execute("INSERT INTO servico(id, unidade_id, nome, duracao_minutos, preco) VALUES (2, 1, 'Barba', 20, 30)");
        jdbc.execute("INSERT INTO variacao_servico(servico_id, nome, preco, duracao_minutos) VALUES (1, 'Social', 40, 30)");
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.execute(
                "INSERT INTO variacao_servico(servico_id, nome, preco, duracao_minutos) VALUES (1, ' SOCIAL', 40, 30)"));
        jdbc.execute("INSERT INTO variacao_servico(servico_id, nome, preco, duracao_minutos) VALUES (2, 'Social', 25, 20)");
    }

    /** Cada linha viola uma regra: nome curto, preco negativo, duracao zero, intervalo negativo, ordem, servico. */
    @ParameterizedTest
    @ValueSource(strings = {
            "1, ' x ', 10, 30, NULL, 0",
            "1, 'Tesoura', -0.01, 30, NULL, 0",
            "1, 'Tesoura', 10, 0, NULL, 0",
            "1, 'Tesoura', 10, 30, -5, 0",
            "1, 'Tesoura', 10, 30, NULL, 1000",
            "999, 'Tesoura', 10, 30, NULL, 0"})
    void bancoRecusaVariacaoInvalida(String valores) {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.execute(
                "INSERT INTO variacao_servico(servico_id, nome, preco, duracao_minutos, intervalo_minutos, ordem) "
                        + "VALUES (" + valores + ")"));
    }
    @Test
    void variacaoExistenteGanhaRecomendacoesVaziasEFotoComecaForaDaCapa() {
        long variacao = variacao(41, "Navalhado");
        assertNull(jdbc.queryForObject("SELECT indicado_para FROM variacao_servico WHERE id = ?", String.class, variacao));
        jdbc.update("INSERT INTO foto_variacao(id, variacao_id, arquivo, tipo_conteudo, tamanho_bytes, largura, altura,"
                + " texto_alternativo) VALUES (500, ?, 'a1', 'image/png', 1000, 800, 600, 'Corte navalhado')", variacao);
        var foto = jdbc.queryForMap("SELECT capa, ordem FROM foto_variacao WHERE id = 500");
        assertEquals(Boolean.FALSE, foto.get("capa"));
        assertEquals(0, foto.get("ordem"));
    }

    @Test
    void cadaVariacaoTemNoMaximoUmaCapa() {
        long variacao = variacao(42, "Pigmentado");
        long outra = variacao(43, "Risco");
        jdbc.update(foto("b1", true), variacao);
        jdbc.update(foto("b2", false), variacao);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(foto("b3", true), variacao));
        jdbc.update(foto("b4", true), outra);
    }

    /** Cada linha viola uma regra: tipo, tamanho, dimensao, texto alternativo, ordem. */
    @ParameterizedTest
    @ValueSource(strings = {
            "'image/gif', 1000, 800, 800, 'Foto do corte', 0",
            "'image/png', 0, 800, 800, 'Foto do corte', 0",
            "'image/png', 2097153, 800, 800, 'Foto do corte', 0",
            "'image/png', 1000, 199, 800, 'Foto do corte', 0",
            "'image/png', 1000, 800, 4001, 'Foto do corte', 0",
            "'image/png', 1000, 800, 800, ' a ', 0",
            "'image/png', 1000, 800, 800, 'Foto do corte', 1000"})
    void bancoRecusaFotoInvalida(String valores) {
        long variacao = variacao(44, "Social curto");
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO foto_variacao(variacao_id, arquivo, tipo_conteudo, tamanho_bytes, largura, altura,"
                        + " texto_alternativo, ordem) VALUES (?, 'c" + valores.hashCode() + "', " + valores + ")",
                variacao));
    }

    @Test
    void miniaturaETodaPreenchidaOuTodaNulaEMenorQueAOriginal() {
        long variacao = variacao(46, "Undercut");
        String colunas = "INSERT INTO foto_variacao(variacao_id, arquivo, tipo_conteudo, tamanho_bytes, largura, altura,"
                + " texto_alternativo, arquivo_miniatura, largura_miniatura, altura_miniatura) VALUES (?, ?,"
                + " 'image/png', 10, 1200, 800, 'Foto', ";
        jdbc.update(colunas + "'m1', 400, 267)", variacao, "e1");
        jdbc.update(colunas + "NULL, NULL, NULL)", variacao, "e2");
        for (String invalida : new String[] {"'m2', NULL, 267)", "NULL, 400, 267)", "'m3', 401, 267)",
                "'m4', 0, 267)", "'m1', 400, 267)"}) {
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(colunas + invalida, variacao, "e" + invalida.hashCode()), invalida);
        }
    }

    @Test
    void miniaturaNaoPassaDasDimensoesDaFotoOriginal() {
        long variacao = variacao(47, "Mullet");
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO foto_variacao(variacao_id, arquivo, tipo_conteudo, tamanho_bytes, largura, altura,"
                        + " texto_alternativo, arquivo_miniatura, largura_miniatura, altura_miniatura)"
                        + " VALUES (?, 'g1', 'image/png', 10, 300, 300, 'Foto', 'g2', 400, 300)", variacao));
    }

    @Test
    void condicaoDoProfissionalSoExisteParaQuemEstaHabilitado() {
        habilitar(70, "Ana");
        jdbc.update("INSERT INTO condicao_profissional_servico(servico_id, profissional_id, preco) VALUES (1, 70, 80)");
        jdbc.execute("INSERT INTO profissional(id, nome, unidade_id) VALUES (71, 'Bruno', 1)");
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO condicao_profissional_servico(servico_id, profissional_id, preco) VALUES (1, 71, 80)"));
    }

    @Test
    void desabilitarOProfissionalApagaAsCondicoesDele() {
        habilitar(72, "Carla");
        jdbc.update("INSERT INTO condicao_profissional_servico(servico_id, profissional_id, duracao_minutos)"
                + " VALUES (1, 72, 60)");

        jdbc.update("DELETE FROM servico_profissional WHERE servico_id = 1 AND profissional_id = 72");

        assertEquals(0, jdbc.queryForObject(
                "SELECT count(*) FROM condicao_profissional_servico WHERE profissional_id = 72", Integer.class));
        assertEquals(45, jdbc.queryForObject("SELECT duracao_minutos FROM servico WHERE id = 1", Integer.class));
    }

    /** Cada linha viola uma regra: preco negativo, duracao zero, intervalo negativo, nenhum valor. */
    @ParameterizedTest
    @ValueSource(strings = {"-0.01, NULL, NULL", "NULL, 0, NULL", "NULL, NULL, -1", "NULL, NULL, NULL"})
    void bancoRecusaCondicaoInvalida(String valores) {
        habilitar(73, "Davi");
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO condicao_profissional_servico(servico_id, profissional_id, preco, duracao_minutos,"
                        + " intervalo_minutos) VALUES (1, 73, " + valores + ")"));
    }

    /** Cria (uma vez) o profissional na filial do servico legado e o habilita nele. */
    private static void habilitar(long id, String nome) {
        jdbc.update("INSERT INTO profissional(id, nome, unidade_id) VALUES (?, ?, 1) ON CONFLICT (id) DO NOTHING", id, nome);
        jdbc.update("INSERT INTO servico_profissional(servico_id, profissional_id) VALUES (1, ?) ON CONFLICT DO NOTHING",
                id);
    }

    @Test
    void nomeDoArquivoEUnico() {
        long variacao = variacao(45, "Moicano");
        jdbc.update(foto("d1", false), variacao);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(foto("d1", false), variacao));
    }

    private static String foto(String arquivo, boolean capa) {
        return "INSERT INTO foto_variacao(variacao_id, arquivo, tipo_conteudo, tamanho_bytes, largura, altura,"
                + " texto_alternativo, capa) VALUES (?, '" + arquivo + "', 'image/jpeg', 500, 400, 400, 'Foto', " + capa + ")";
    }

    /** Cria (uma vez) a variacao com o id pedido no servico legado. */
    private static long variacao(long id, String nome) {
        jdbc.update("INSERT INTO variacao_servico(id, servico_id, nome, preco, duracao_minutos) VALUES (?, 1, ?, 50, 40)"
                + " ON CONFLICT (id) DO NOTHING", id, nome);
        return id;
    }
}
