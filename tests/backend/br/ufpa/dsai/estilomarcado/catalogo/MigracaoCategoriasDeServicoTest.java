package br.ufpa.dsai.estilomarcado.catalogo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * A V200 cria categorias sem mudar o significado dos servicos que ja existiam.
 */
@Testcontainers
class MigracaoCategoriasDeServicoTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    static JdbcTemplate jdbc;

    /** Banco no estado anterior a V200, com um servico ja cadastrado. */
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
}
