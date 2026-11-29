package br.ufpa.dsai.estilomarcado.regressao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Condicoes acordadas na reserva: nome do servico, preco, duracao e intervalo
 * ficam gravados no atendimento. Mudar o catalogo depois nao altera reservas
 * ja feitas, nem a ocupacao que elas fazem na agenda.
 */
class CondicoesAcordadasTest extends CenarioDeAgenda {

    private static final String CORTE_PREMIUM = "{\"nome\":\"Corte premium\",\"duracaoMinutos\":60,"
            + "\"intervaloMinutos\":30,\"preco\":99.90,\"profissionalIds\":[%d,%d]}";

    private Equipe centro;
    private Usuario joana;
    private long reserva;

    @BeforeEach
    void cenario() throws Exception {
        centro = equipe("Centro");
        joana = cliente("Joana");
        reserva = id(reservar(joana, centro, centro.ana(), SEGUNDA.atTime(10, 0))
                .andExpect(status().isCreated()).andReturn());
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
        List<String> inicios = campo(horarios(centro, centro.corte(), SEGUNDA, centro.ana()).andReturn(),
                "$.horarios[*].inicio");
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
}
