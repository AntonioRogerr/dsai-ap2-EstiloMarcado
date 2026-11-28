package br.ufpa.dsai.estilomarcado.versao;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.jayway.jsonpath.JsonPath;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class VersaoIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired Flyway flyway;

    @Test
    void visitanteSemSessaoConsultaAVersaoComOSchemaDoBanco() throws Exception {
        String maiorMigration = jdbcTemplate.queryForObject(
                "select max(cast(version as integer))::text from flyway_schema_history where success",
                String.class);

        mockMvc.perform(get("/api/versao"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.commit").value("desconhecido"))
                .andExpect(jsonPath("$.versaoSchema").value(maiorMigration));
    }

    @Test
    void dataDoBuildVemDoBuildInfoEmIso8601() throws Exception {
        String resposta = mockMvc.perform(get("/api/versao"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String dataBuild = JsonPath.read(resposta, "$.dataBuild");
        assertNotNull(dataBuild, "o pom.xml precisa gerar META-INF/build-info.properties");
        Instant.parse(dataBuild);
    }

    @Test
    void flywayAceitaMigrationQueChegaForaDaOrdemNumerica() {
        assertTrue(flyway.getConfiguration().isOutOfOrder());
    }
}
