package br.ufpa.dsai.estilomarcado.regressao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;

import br.ufpa.dsai.estilomarcado.autenticacao.security.UsuarioPrincipal;

/**
 * Matriz de permissao das rotas de agendamento: o cliente so alcanca as
 * proprias reservas, a equipe so a propria filial e o profissional fica fora
 * das rotas da recepcao.
 */
class PermissoesDeAgendamentoTest extends MatrizDeAcesso {

    private static final String PERIODO = "de=2026-10-01&ate=2026-10-31";

    @ParameterizedTest(name = "{0} detalha a reserva: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 200", "OUTRO_CLIENTE, 404", "PROFISSIONAL, 403", "RECEPCAO, 200",
            "ADMIN, 200", "RECEPCAO_NORTE, 404", "ADMIN_NORTE, 404"})
    void detalhe(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, get("/api/agendamentos/{id}", reservaDoDono)));
    }

    @ParameterizedTest(name = "{0} consulta horarios para reagendar: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 200", "OUTRO_CLIENTE, 404", "PROFISSIONAL, 403", "RECEPCAO, 200",
            "ADMIN, 200", "RECEPCAO_NORTE, 404", "ADMIN_NORTE, 404"})
    void horariosParaReagendar(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, get("/api/agendamentos/{id}/horarios-reagendamento", reservaDoDono)
                .param("data", SEGUNDA.toString())));
    }

    @ParameterizedTest(name = "{0} confirma: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 403", "OUTRO_CLIENTE, 403", "PROFISSIONAL, 403", "RECEPCAO, 200",
            "ADMIN, 200", "RECEPCAO_NORTE, 404", "ADMIN_NORTE, 404"})
    void confirmacao(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, post("/api/agendamentos/{id}/confirmacoes", reservaDoDono)));
        assertEquals(esperado == 200 ? "CONFIRMADO" : "AGENDADO", situacao());
    }

    @ParameterizedTest(name = "{0} cancela: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 200", "OUTRO_CLIENTE, 404", "PROFISSIONAL, 403", "RECEPCAO, 200",
            "ADMIN, 200", "RECEPCAO_NORTE, 404", "ADMIN_NORTE, 404"})
    void cancelamento(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, post("/api/agendamentos/{id}/cancelamentos", reservaDoDono)));
        assertEquals(esperado == 200 ? "CANCELADO" : "AGENDADO", situacao());
    }

    @ParameterizedTest(name = "{0} reagenda: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 200", "OUTRO_CLIENTE, 404", "PROFISSIONAL, 403", "RECEPCAO, 200",
            "ADMIN, 200", "RECEPCAO_NORTE, 404", "ADMIN_NORTE, 404"})
    void reagendamento(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, patch("/api/agendamentos/{id}/reagendamento", reservaDoDono),
                "{\"inicio\":\"2026-10-05T15:00:00\"}"));
        assertEquals(esperado == 200 ? 15 : 10, jdbc.queryForObject(
                "select extract(hour from inicio)::int from atendimento where id=?", Integer.class, reservaDoDono));
    }

    @ParameterizedTest(name = "{0} reserva no Centro: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 201", "OUTRO_CLIENTE, 201", "PROFISSIONAL, 403", "RECEPCAO, 201",
            "ADMIN, 201", "RECEPCAO_NORTE, 404", "ADMIN_NORTE, 404"})
    void reserva(String ator, int esperado) throws Exception {
        String avulso = ator.startsWith("RECEPCAO") || ator.startsWith("ADMIN") ? ",\"clienteNome\":\"Balcao\"" : "";
        assertEquals(esperado, responde(ator, post("/api/unidades/{u}/agendamentos", centro.unidade().getId())
                .header("Idempotency-Key", UUID.randomUUID().toString()), "{\"servicoId\":" + centro.corte().getId()
                + ",\"profissionalId\":" + centro.bruno().getId() + ",\"inicio\":\"2026-10-05T10:00:00\"" + avulso + "}"));
        assertEquals(esperado == 201 ? 2 : 1, contar("select count(*) from atendimento"));
    }

    @ParameterizedTest(name = "{0} lista a agenda da filial: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 403", "PROFISSIONAL, 403", "RECEPCAO, 200", "ADMIN, 200",
            "RECEPCAO_NORTE, 404", "ADMIN_NORTE, 404"})
    void agendaDaFilial(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, get("/api/unidades/{u}/agendamentos?" + PERIODO,
                centro.unidade().getId())));
    }

    @ParameterizedTest(name = "{0} lista os clientes da filial: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 403", "PROFISSIONAL, 403", "RECEPCAO, 200", "ADMIN, 200",
            "RECEPCAO_NORTE, 404", "ADMIN_NORTE, 404"})
    void clientesDaFilial(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, get("/api/unidades/{u}/clientes", centro.unidade().getId())));
    }

    @ParameterizedTest(name = "{0} abre {1}: {2}")
    @CsvSource({
            "ANONIMO, /api/me/agendamentos?" + PERIODO + ", 401",
            "DONO, /api/me/agendamentos?" + PERIODO + ", 200",
            "PROFISSIONAL, /api/me/agendamentos?" + PERIODO + ", 403",
            "RECEPCAO, /api/me/agendamentos?" + PERIODO + ", 403",
            "ANONIMO, /api/me/painel, 401",
            "DONO, /api/me/painel, 200",
            "PROFISSIONAL, /api/me/painel, 403",
            "ADMIN, /api/me/painel, 403",
            "ANONIMO, /api/me/filiais, 401",
            "DONO, /api/me/filiais, 200",
            "RECEPCAO, /api/me/filiais, 403"
    })
    void rotasDoCliente(String ator, String rota, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, get(rota)));
    }

    @ParameterizedTest(name = "{0} sem CSRF em {1}: 403")
    @CsvSource({"DONO, cancelamentos", "RECEPCAO, confirmacoes", "ADMIN, cancelamentos"})
    void escritaSemCsrfERecusada(String ator, String acao) throws Exception {
        UsuarioPrincipal principal = UsuarioPrincipal.from("DONO".equals(ator) ? dono
                : "RECEPCAO".equals(ator) ? centro.recepcao() : centro.admin());
        mvc.perform(post("/api/agendamentos/{id}/" + acao, reservaDoDono).with(user(principal))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        assertEquals("AGENDADO", situacao());
    }

    @Test
    void clienteNaoVeOIdInternoDoClienteMasAEquipeVe() throws Exception {
        assertNull(campo(como("DONO", get("/api/agendamentos/{id}", reservaDoDono)).andReturn(), "$.clienteId"));
        assertNotNull(campo(como("RECEPCAO", get("/api/agendamentos/{id}", reservaDoDono)).andReturn(), "$.clienteId"));
    }

    @Test
    void agendaDeCadaFilialMostraSoAsReservasDela() throws Exception {
        reservar(dono, norte, norte.bruno(), SEGUNDA.atTime(11, 0)).andExpect(status().isCreated());
        List<Integer> doCentro = campo(como("RECEPCAO", get("/api/unidades/{u}/agendamentos?" + PERIODO,
                centro.unidade().getId())).andReturn(), "$[*].unidadeId");
        List<Integer> doNorte = campo(como("ADMIN_NORTE", get("/api/unidades/{u}/agendamentos?" + PERIODO,
                norte.unidade().getId())).andReturn(), "$[*].unidadeId");
        assertEquals(List.of(centro.unidade().getId().intValue()), doCentro);
        assertEquals(List.of(norte.unidade().getId().intValue()), doNorte);
        List<Integer> doCliente = campo(como("DONO", get("/api/me/agendamentos?" + PERIODO)).andReturn(), "$[*].id");
        assertEquals(2, doCliente.size());
        assertEquals(List.of(), campo(como("OUTRO_CLIENTE", get("/api/me/agendamentos?" + PERIODO)).andReturn(), "$"));
    }

    private String situacao() {
        return jdbc.queryForObject("select status from atendimento where id=?", String.class, reservaDoDono);
    }
}
