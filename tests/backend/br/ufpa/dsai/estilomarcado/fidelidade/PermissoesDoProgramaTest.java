package br.ufpa.dsai.estilomarcado.fidelidade;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import br.ufpa.dsai.estilomarcado.regressao.MatrizDeAcesso;

/**
 * Quem usa cada rota das regras do estabelecimento Centro. Ha uma versao
 * vigente (1) e uma programada (2).
 */
class PermissoesDoProgramaTest extends MatrizDeAcesso {

    static final String BASE = "/api/estabelecimentos/{id}/fidelidade/regras";
    static final String NOVA = "{\"vigenteDesde\": \"2026-12-01T03:00:00Z\", \"pontosPorAtendimento\": 5}";

    long estabelecimento;

    @BeforeEach
    void publicarVersoes() throws Exception {
        estabelecimento = centro.unidade().getEstabelecimento().getId();
        como("ADMIN", post(BASE, estabelecimento), "{\"pontosPorAtendimento\": 10}")
                .andExpect(status().isCreated());
        como("ADMIN", post(BASE, estabelecimento),
                "{\"vigenteDesde\": \"2026-11-01T03:00:00Z\", \"pontosPorAtendimento\": 20}")
                .andExpect(status().isCreated());
    }

    @ParameterizedTest(name = "{0} consulta o historico: {1}")
    @CsvSource({
            "ADMIN, 200", "RECEPCAO, 200", "PROFISSIONAL, 403", "DONO, 403",
            "ADMIN_NORTE, 404", "RECEPCAO_NORTE, 404", "PROFISSIONAL_NORTE, 403", "ANONIMO, 401"
    })
    void historico(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, get(BASE, estabelecimento)));
        assertEquals(esperado, responde(ator, get(BASE + "/1", estabelecimento)));
        assertEquals(esperado, responde(ator, get(BASE + "/vigente", estabelecimento)));
    }

    @ParameterizedTest(name = "{0} publica: {1}")
    @CsvSource({
            "ADMIN, 201", "RECEPCAO, 403", "PROFISSIONAL, 403", "DONO, 403", "OUTRO_CLIENTE, 403",
            "ADMIN_NORTE, 404", "RECEPCAO_NORTE, 403", "ANONIMO, 401"
    })
    void publicacao(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, post(BASE, estabelecimento), NOVA));
        assertEquals(esperado == 201 ? 3 : 2, contar("select count(*) from regra_fidelidade_versao "
                + "where estabelecimento_id = ?", estabelecimento));
    }

    @ParameterizedTest(name = "{0} cancela: {1}")
    @CsvSource({
            "ADMIN, 200", "RECEPCAO, 403", "PROFISSIONAL, 403", "DONO, 403",
            "ADMIN_NORTE, 404", "ANONIMO, 401"
    })
    void cancelamento(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, delete(BASE + "/2", estabelecimento)));
        assertEquals(esperado == 200 ? 1 : 0,
                contar("select count(*) from regra_fidelidade_versao where cancelada_em is not null"));
    }

    @ParameterizedTest(name = "{0} simula, calcula o impacto e compara: {1}")
    @CsvSource({
            "ADMIN, 200", "RECEPCAO, 200", "PROFISSIONAL, 403", "DONO, 403", "OUTRO_CLIENTE, 403",
            "ADMIN_NORTE, 404", "RECEPCAO_NORTE, 404", "PROFISSIONAL_NORTE, 403", "ANONIMO, 401"
    })
    void consultasDaEquipe(String ator, int esperado) throws Exception {
        String base = "/api/estabelecimentos/{id}/fidelidade";
        assertEquals(esperado, responde(ator, post(base + "/simulacao", estabelecimento),
                "{\"servicoId\": %d, \"preco\": 50}".formatted(centro.corte().getId())));
        assertEquals(esperado, responde(ator, post(base + "/impacto", estabelecimento),
                "{\"de\": \"2026-09-01\", \"ate\": \"2026-09-30\", \"proposta\": {\"pontosPorAtendimento\": 1}}"));
        assertEquals(esperado, responde(ator, get(BASE + "/1/comparacao/2", estabelecimento)));
    }

    @ParameterizedTest(name = "{0} ve os pontos previstos da reserva do dono: {1}")
    @CsvSource({
            "DONO, 200", "RECEPCAO, 200", "ADMIN, 200", "OUTRO_CLIENTE, 404", "PROFISSIONAL, 403",
            "RECEPCAO_NORTE, 404", "ADMIN_NORTE, 404", "ANONIMO, 401"
    })
    void pontosPrevistos(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, get("/api/agendamentos/{id}/pontos-previstos", reservaDoDono)));
    }
}
