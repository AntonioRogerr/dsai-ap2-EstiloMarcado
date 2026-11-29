package br.ufpa.dsai.estilomarcado.regressao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Ciclo de vida da reserva: confirmar e cancelar sao idempotentes, nada muda
 * depois que o atendimento comecou, reserva cancelada nao volta pela porta
 * dos fundos e cada transicao fica registrada uma unica vez.
 */
class CicloDeVidaDaReservaTest extends CenarioDeAgenda {

    private Equipe centro;
    private Usuario joana;
    private long reserva;

    @BeforeEach
    void reservaDeSegunda() throws Exception {
        centro = equipe("Centro");
        joana = cliente("Joana");
        reserva = id(reservar(joana, centro, centro.ana(), SEGUNDA.atTime(10, 0))
                .andExpect(status().isCreated()).andReturn());
    }

    @Test
    void confirmarDuasVezesRegistraUmaConfirmacao() throws Exception {
        confirmar().andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMADO"));
        confirmar().andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMADO"));
        assertEquals(List.of("CRIACAO", "CONFIRMACAO"), eventos());
    }

    @Test
    void cancelarDuasVezesRegistraUmCancelamentoELiberaAAgenda() throws Exception {
        cancelar("{\"motivo\":\"Viagem\"}").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELADO"));
        cancelar(null).andExpect(status().isOk()).andExpect(jsonPath("$.motivoCancelamento").value("Viagem"));
        assertEquals(List.of("CRIACAO", "CANCELAMENTO"), eventos());
        assertEquals(0, contar("select count(*) from agenda_ocupacao where ativa"));
    }

    @ParameterizedTest(name = "depois de cancelar, {0} responde 409")
    @CsvSource({"confirmar", "reagendar"})
    void reservaCanceladaNaoVoltaAAgenda(String acao) throws Exception {
        cancelar(null).andExpect(status().isOk());
        ResultActions resposta = "confirmar".equals(acao) ? confirmar() : reagendar("2026-10-05T15:00:00");
        resposta.andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("AGENDAMENTO_CANCELADO"));
        assertEquals("CANCELADO", situacao());
        assertEquals(0, contar("select count(*) from agenda_ocupacao where ativa"));
    }

    @Test
    void reagendarReservaConfirmadaVoltaParaAgendada() throws Exception {
        confirmar().andExpect(status().isOk());
        reagendar("2026-10-05T15:00:00").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("AGENDADO"));
        Map<String, Object> evento = jdbc.queryForMap("select estado_anterior, estado_novo, inicio_anterior::text as de,"
                + " inicio_novo::text as para from agendamento_evento where tipo='REAGENDAMENTO' and atendimento_id=?",
                reserva);
        assertEquals("CONFIRMADO", evento.get("estado_anterior"));
        assertEquals("AGENDADO", evento.get("estado_novo"));
        assertEquals("2026-10-05 10:00:00", evento.get("de"));
        assertEquals("2026-10-05 15:00:00", evento.get("para"));
    }

    @Test
    void motivoDoCancelamentoTemAte500Caracteres() throws Exception {
        cancelar("{\"motivo\":\"" + "x".repeat(501) + "\"}").andExpect(status().isBadRequest());
        assertEquals("AGENDADO", situacao());
        cancelar("{\"motivo\":\"" + "x".repeat(500) + "\"}").andExpect(status().isOk());
        assertEquals(500, jdbc.queryForObject("select length(motivo_cancelamento) from atendimento where id=?",
                Integer.class, reserva));
    }

    @Test
    void reagendamentoSemInicioERecusado() throws Exception {
        como(joana, patch("/api/agendamentos/{id}/reagendamento", reserva), "{}").andExpect(status().isBadRequest());
        assertEquals(List.of("CRIACAO"), eventos());
    }

    @Test
    void atendimentoQueJaComecouNaoMudaMais() throws Exception {
        long agora = id(reservar(cliente("Pedro"), centro, centro.bruno(), HOJE.atTime(9, 0))
                .andExpect(status().isCreated()).andReturn());
        String rota = "/api/agendamentos/{id}";
        como(centro.recepcao(), post(rota + "/confirmacoes", agora))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("AGENDAMENTO_INICIADO"));
        como(centro.recepcao(), post(rota + "/cancelamentos", agora))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("AGENDAMENTO_INICIADO"));
        como(centro.recepcao(), patch(rota + "/reagendamento", agora), "{\"inicio\":\"2026-10-05T15:00:00\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("AGENDAMENTO_INICIADO"));
        como(centro.recepcao(), get(rota + "/horarios-reagendamento", agora).param("data", SEGUNDA.toString()))
                .andExpect(status().isConflict());
        assertEquals("AGENDADO", jdbc.queryForObject("select status from atendimento where id=?", String.class, agora));
    }

    @ParameterizedTest(name = "{0} em reserva inexistente responde 404")
    @CsvSource({"detalhe", "confirmacao", "cancelamento", "reagendamento"})
    void reservaInexistente(String acao) throws Exception {
        long inexistente = reserva + 1000;
        ResultActions resposta = switch (acao) {
            case "detalhe" -> como(centro.recepcao(), get("/api/agendamentos/{id}", inexistente));
            case "confirmacao" -> como(centro.recepcao(), post("/api/agendamentos/{id}/confirmacoes", inexistente));
            case "cancelamento" -> como(joana, post("/api/agendamentos/{id}/cancelamentos", inexistente));
            default -> como(joana, patch("/api/agendamentos/{id}/reagendamento", inexistente),
                    "{\"inicio\":\"2026-10-05T15:00:00\"}");
        };
        resposta.andExpect(status().isNotFound());
    }

    private ResultActions confirmar() throws Exception {
        return como(centro.recepcao(), post("/api/agendamentos/{id}/confirmacoes", reserva));
    }

    private ResultActions cancelar(String corpo) throws Exception {
        return corpo == null ? como(joana, post("/api/agendamentos/{id}/cancelamentos", reserva))
                : como(joana, post("/api/agendamentos/{id}/cancelamentos", reserva), corpo);
    }

    private ResultActions reagendar(String inicio) throws Exception {
        return como(joana, patch("/api/agendamentos/{id}/reagendamento", reserva), "{\"inicio\":\"" + inicio + "\"}");
    }

    private String situacao() {
        return jdbc.queryForObject("select status from atendimento where id=?", String.class, reserva);
    }

    private List<String> eventos() {
        return jdbc.queryForList("select tipo from agendamento_evento where atendimento_id=? order by id",
                String.class, reserva);
    }
}
