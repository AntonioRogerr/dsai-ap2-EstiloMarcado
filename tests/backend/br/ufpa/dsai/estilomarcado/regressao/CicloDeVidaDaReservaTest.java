package br.ufpa.dsai.estilomarcado.regressao;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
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
 * dos fundos e cada transicao fica registrada uma unica vez. As condicoes
 * acordadas (nome do servico, preco, duracao e intervalo) ficam gravadas no
 * atendimento: mudar o catalogo depois nao altera reservas ja feitas, nem a
 * ocupacao que elas fazem na agenda.
 */
class CicloDeVidaDaReservaTest extends CenarioDeAgenda {

    private static final String CORTE_PREMIUM = "{\"nome\":\"Corte premium\",\"duracaoMinutos\":60,"
            + "\"intervaloMinutos\":30,\"preco\":99.90,\"profissionalIds\":[%d,%d]}";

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

    @Test
    void reservaGravaAsCondicoesDoServicoNoMomento() {
        Map<String, Object> gravado = condicoes();
        assertEquals("Corte", gravado.get("servico_nome"));
        assertEquals(0, new BigDecimal("50.00").compareTo((BigDecimal) gravado.get("preco_acordado")));
        assertEquals(30, gravado.get("duracao_minutos"));
        assertEquals(0, gravado.get("intervalo_minutos"));
        assertEquals("America/Sao_Paulo", gravado.get("fuso_horario_agendamento"));
    }

    @Test
    void mudarNomePrecoDuracaoEIntervaloNaoAlteraAReserva() throws Exception {
        alterarCorte();
        assertEquals(Map.of("servico_nome", "Corte", "preco_acordado", new BigDecimal("50.00"),
                "duracao_minutos", 30, "intervalo_minutos", 0, "fuso_horario_agendamento", "America/Sao_Paulo"),
                condicoes());
        como(joana, get("/api/agendamentos/{id}", reserva))
                .andExpect(jsonPath("$.servicoNome").value("Corte"))
                .andExpect(jsonPath("$.precoAcordado").value(50.0))
                .andExpect(jsonPath("$.fim").value("2026-10-05T10:30:00"));
    }

    @Test
    void agendaContinuaOcupadaSoPelaDuracaoAcordada() throws Exception {
        alterarCorte();
        List<String> inicios = inicios(centro, centro.corte(), SEGUNDA, centro.ana());
        assertTrue(inicios.contains("2026-10-05T10:30:00"), inicios.toString());
        assertFalse(inicios.contains("2026-10-05T10:15:00"), inicios.toString());
        assertFalse(inicios.contains("2026-10-05T09:00:00"), "o intervalo novo vale para o candidato: " + inicios);
        assertEquals(1, contar("select count(*) from agenda_ocupacao where ativa and duracao_minutos=30"
                + " and intervalo_minutos=0"));
    }

    @Test
    void reservaNovaUsaAsCondicoesNovas() throws Exception {
        alterarCorte();
        long nova = id(reservar(cliente("Pedro"), centro, centro.bruno(), SEGUNDA.atTime(10, 0))
                .andExpect(status().isCreated()).andReturn());
        Map<String, Object> gravado = jdbc.queryForMap("select servico_nome, preco_acordado, duracao_minutos,"
                + " intervalo_minutos from atendimento where id=?", nova);
        assertEquals("Corte premium", gravado.get("servico_nome"));
        assertEquals(0, new BigDecimal("99.90").compareTo((BigDecimal) gravado.get("preco_acordado")));
        assertEquals(60, gravado.get("duracao_minutos"));
        assertEquals(30, gravado.get("intervalo_minutos"));
    }

    @Test
    void reagendarConfirmarECancelarMantemAsCondicoes() throws Exception {
        alterarCorte();
        como(joana, patch("/api/agendamentos/{id}/reagendamento", reserva), "{\"inicio\":\"2026-10-05T11:30:00\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fim").value("2026-10-05T12:00:00"))
                .andExpect(jsonPath("$.precoAcordado").value(50.0));
        como(centro.recepcao(), post("/api/agendamentos/{id}/confirmacoes", reserva)).andExpect(status().isOk());
        como(joana, post("/api/agendamentos/{id}/cancelamentos", reserva)).andExpect(status().isOk());
        assertEquals("Corte", condicoes().get("servico_nome"));
        assertEquals(30, condicoes().get("duracao_minutos"));
    }

    @Test
    void reagendamentoUsaADuracaoAcordadaParaCaberNaJornada() throws Exception {
        alterarCorte();
        List<String> opcoes = campo(como(joana, get("/api/agendamentos/{id}/horarios-reagendamento", reserva)
                .param("data", SEGUNDA.toString())).andReturn(), "$.horarios[*].inicio");
        assertTrue(opcoes.contains("2026-10-05T11:30:00"), opcoes.toString());
        assertTrue(opcoes.contains("2026-10-05T10:00:00"), "o proprio horario continua opcao: " + opcoes);
        assertEquals(26, opcoes.size());
    }

    @Test
    void desativarOServicoOuOProfissionalNaoApagaAReserva() throws Exception {
        como(centro.admin(), patch("/api/servicos/{id}/desativar", centro.corte().getId())).andExpect(status().isOk());
        como(centro.admin(), patch("/api/unidades/{u}/profissionais/{p}", centro.unidade().getId(),
                centro.ana().getId()), "{\"nome\":\"Ana Centro\",\"ativo\":false}")
                .andExpect(status().isOk());
        assertEquals("AGENDADO", jdbc.queryForObject("select status from atendimento where id=?", String.class,
                reserva));
        assertEquals("Corte", condicoes().get("servico_nome"));
        como(joana, get("/api/me/agendamentos?de=2026-10-01&ate=2026-10-31"))
                .andExpect(jsonPath("$[0].servicoNome").value("Corte"))
                .andExpect(jsonPath("$[0].precoAcordado").value(50.0));
    }

    private void alterarCorte() throws Exception {
        como(centro.admin(), put("/api/servicos/{id}", centro.corte().getId()),
                CORTE_PREMIUM.formatted(centro.ana().getId(), centro.bruno().getId())).andExpect(status().isOk());
    }

    private Map<String, Object> condicoes() {
        return jdbc.queryForMap("select servico_nome, preco_acordado, duracao_minutos, intervalo_minutos,"
                + " fuso_horario_agendamento from atendimento where id=?", reserva);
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
