package br.ufpa.dsai.estilomarcado.comparecimento;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.ZoneId;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import br.ufpa.dsai.estilomarcado.autenticacao.model.PerfilUsuario;
import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.regressao.MatrizDeAcesso;

/**
 * Quem registra e corrige o comparecimento da reserva da Joana com a Ana, no
 * Centro, as 10:00 de segunda. O relogio ja esta em 10:30 do mesmo dia.
 */
class PermissoesDeComparecimentoTest extends MatrizDeAcesso {

    private static final String REALIZADO = "{\"resultado\":\"REALIZADO\"}";

    @BeforeEach
    void chegarAoAtendimento() {
        RELOGIO.irPara(SEGUNDA.atTime(10, 30).atZone(ZoneId.of("America/Sao_Paulo")).toInstant());
    }

    @ParameterizedTest(name = "{0} registra: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 403", "OUTRO_CLIENTE, 403", "PROFISSIONAL, 200",
            "PROFISSIONAL_NORTE, 404", "RECEPCAO, 200", "ADMIN, 200", "RECEPCAO_NORTE, 404", "ADMIN_NORTE, 404"})
    void registro(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, post("/api/agendamentos/{id}/comparecimento", reservaDoDono), REALIZADO));
        assertEquals(esperado == 200 ? "REALIZADO" : "AGENDADO", situacao());
    }

    @ParameterizedTest(name = "{0} corrige: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 403", "OUTRO_CLIENTE, 403", "PROFISSIONAL, 200",
            "PROFISSIONAL_NORTE, 404", "RECEPCAO, 200", "ADMIN, 200", "RECEPCAO_NORTE, 404", "ADMIN_NORTE, 404"})
    void correcao(String ator, int esperado) throws Exception {
        assertEquals(200, responde("RECEPCAO", post("/api/agendamentos/{id}/comparecimento", reservaDoDono), REALIZADO));
        assertEquals(esperado, responde(ator, patch("/api/agendamentos/{id}/comparecimento", reservaDoDono),
                "{\"resultado\":\"NAO_COMPARECEU\",\"motivo\":\"cliente nao veio\"}"));
        assertEquals(esperado == 200 ? "NAO_COMPARECEU" : "REALIZADO", situacao());
    }

    @ParameterizedTest(name = "{0} consulta o historico: {1}")
    @CsvSource({"ANONIMO, 401", "DONO, 403", "OUTRO_CLIENTE, 403", "PROFISSIONAL, 200",
            "PROFISSIONAL_NORTE, 404", "RECEPCAO, 200", "ADMIN, 200", "RECEPCAO_NORTE, 404", "ADMIN_NORTE, 404"})
    void historico(String ator, int esperado) throws Exception {
        assertEquals(esperado, responde(ator, get("/api/agendamentos/{id}/comparecimento/historico", reservaDoDono)));
    }

    @Test
    void profissionalDaMesmaFilialNaoRegistraNaAgendaDeOutro() throws Exception {
        Usuario contaBruno = conta(PerfilUsuario.PROFISSIONAL, centro.unidade(), centro.bruno());
        como(contaBruno, post("/api/agendamentos/{id}/comparecimento", reservaDoDono), REALIZADO)
                .andExpect(status().isNotFound());
        assertEquals("AGENDADO", situacao());
    }

    @Test
    void profissionalRegistraNaPropriaAgendaEAutoriaFicaComEle() throws Exception {
        como(centro.contaAna(), post("/api/agendamentos/{id}/comparecimento", reservaDoDono),
                "{\"resultado\":\"NAO_COMPARECEU\"}").andExpect(status().isOk());
        assertEquals(centro.contaAna().getId(), jdbc.queryForObject(
                "select registrado_por from atendimento where id=?", Long.class, reservaDoDono));
        assertEquals(centro.contaAna().getId(), jdbc.queryForObject(
                "select autor_id from agendamento_evento where atendimento_id=? and tipo='FALTA'",
                Long.class, reservaDoDono));
    }

    @Test
    void permissaoEConferidaAntesDasRegrasDoHorario() throws Exception {
        RELOGIO.reiniciar();
        assertEquals(404, responde("RECEPCAO_NORTE", post("/api/agendamentos/{id}/comparecimento", reservaDoDono),
                REALIZADO));
        assertEquals(403, responde("DONO", post("/api/agendamentos/{id}/comparecimento", reservaDoDono), REALIZADO));
        assertEquals(409, responde("RECEPCAO", post("/api/agendamentos/{id}/comparecimento", reservaDoDono),
                REALIZADO));
    }

    private String situacao() {
        return jdbc.queryForObject("select status from atendimento where id=?", String.class, reservaDoDono);
    }
}
