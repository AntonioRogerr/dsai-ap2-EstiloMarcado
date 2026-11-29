package br.ufpa.dsai.estilomarcado.regressao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;

/**
 * A consulta publica e a reserva usam o mesmo motor. Em cada quarto de hora
 * de um dia com jornada especial, bloqueio e reservas existentes, a reserva e
 * aceita se e somente se a consulta ofereceu aquele inicio. O mesmo vale para
 * as opcoes de reagendamento.
 */
class ConsultaEReservaConcordamTest extends CenarioDeAgenda {

    private Equipe centro;
    private Usuario joana;

    @BeforeEach
    void diaComRegras() throws Exception {
        centro = equipe("Centro");
        joana = cliente("Joana");
        como(centro.admin(), post("/api/unidades/{u}/profissionais/{p}/excecoes", centro.unidade().getId(),
                centro.ana().getId()), "{\"data\":\"" + SEGUNDA + "\",\"tipo\":\"JORNADA_ESPECIAL\",\"intervalos\":["
                + "{\"horaInicio\":\"08:10\",\"horaFim\":\"12:00\"},{\"horaInicio\":\"13:00\",\"horaFim\":\"16:20\"}]}")
                .andExpect(status().isCreated());
        como(centro.admin(), post("/api/unidades/{u}/bloqueios", centro.unidade().getId()),
                "{\"data\":\"" + SEGUNDA + "\",\"diaInteiro\":false,\"horaInicio\":\"10:30\",\"horaFim\":\"11:05\"}")
                .andExpect(status().isCreated());
        Servico escova = servico(centro.unidade(), "Escova", 40, 20, centro.ana());
        reservar(cliente("Pedro"), centro, escova, centro.ana(), SEGUNDA.atTime(14, 0), UUID.randomUUID())
                .andExpect(status().isCreated());
        reservar(cliente("Rita"), centro, centro.ana(), SEGUNDA.atTime(9, 0)).andExpect(status().isCreated());
    }

    @ParameterizedTest(name = "servico de {0} min com intervalo de {1}")
    @CsvSource({"30, 0", "20, 10", "45, 15", "60, 0"})
    void reservaAceitaExatamenteOsHorariosOferecidos(int duracao, int intervalo) throws Exception {
        Servico servico = servico(centro.unidade(), "Servico " + duracao + "/" + intervalo, duracao, intervalo,
                centro.ana());
        List<String> oferecidos = campo(horarios(centro, servico, SEGUNDA, centro.ana()).andReturn(),
                "$.horarios[*].inicio");
        assertTrue(oferecidos.size() > 3, oferecidos.toString());

        List<String> aceitos = new ArrayList<>();
        for (LocalDateTime inicio : quartosDeHora(SEGUNDA)) {
            int resposta = reservar(joana, centro, servico, centro.ana(), inicio, UUID.randomUUID())
                    .andReturn().getResponse().getStatus();
            if (resposta == 201) {
                aceitos.add(inicio.toString() + ":00");
                long id = ultimoAtendimento();
                como(joana, post("/api/agendamentos/{id}/cancelamentos", id)).andExpect(status().isOk());
            } else {
                assertEquals(409, resposta, "inicio " + inicio);
            }
        }
        assertEquals(oferecidos, aceitos);
    }

    @Test
    void reagendamentoAceitaExatamenteAsOpcoesOferecidas() throws Exception {
        LocalDateTime origem = SEGUNDA.atTime(15, 0);
        long id = id(reservar(joana, centro, centro.ana(), origem).andExpect(status().isCreated()).andReturn());
        List<String> opcoes = campo(como(joana, get("/api/agendamentos/{id}/horarios-reagendamento", id)
                .param("data", SEGUNDA.toString())).andReturn(), "$.horarios[*].inicio");
        assertTrue(opcoes.contains(origem + ":00"), "o proprio horario continua livre para ele: " + opcoes);

        List<String> aceitos = new ArrayList<>();
        for (LocalDateTime destino : quartosDeHora(SEGUNDA)) {
            int resposta = como(joana, patch("/api/agendamentos/{id}/reagendamento", id),
                    "{\"inicio\":\"" + destino + "\"}").andReturn().getResponse().getStatus();
            if (resposta == 200) {
                aceitos.add(destino + ":00");
                como(joana, patch("/api/agendamentos/{id}/reagendamento", id), "{\"inicio\":\"" + origem + "\"}")
                        .andExpect(status().isOk());
            } else {
                assertEquals(409, resposta, "destino " + destino);
            }
        }
        assertEquals(opcoes, aceitos);
    }

    @Test
    void opcoesDeReagendamentoIgnoramSoAPropriaReserva() throws Exception {
        long id = id(reservar(joana, centro, centro.ana(), SEGUNDA.atTime(15, 0))
                .andExpect(status().isCreated()).andReturn());
        List<String> opcoes = campo(como(joana, get("/api/agendamentos/{id}/horarios-reagendamento", id)
                .param("data", SEGUNDA.toString())).andReturn(), "$.horarios[*].inicio");
        List<String> publicos = campo(horarios(centro, centro.corte(), SEGUNDA, centro.ana()).andReturn(),
                "$.horarios[*].inicio");
        List<String> soNoReagendamento = new ArrayList<>(opcoes);
        soNoReagendamento.removeAll(publicos);
        assertEquals(List.of("2026-10-05T15:00:00", "2026-10-05T15:15:00"),
                soNoReagendamento);
        assertTrue(publicos.stream().allMatch(opcoes::contains));
    }

    @Test
    void opcoesDeReagendamentoRespeitamHorizonteEEstado() throws Exception {
        long id = id(reservar(joana, centro, centro.ana(), SEGUNDA.atTime(15, 0))
                .andExpect(status().isCreated()).andReturn());
        String rota = "/api/agendamentos/{id}/horarios-reagendamento";
        como(joana, get(rota, id).param("data", HOJE.plusDays(60).toString())).andExpect(status().isOk());
        como(joana, get(rota, id).param("data", HOJE.plusDays(61).toString())).andExpect(status().isBadRequest());
        como(joana, get(rota, id).param("data", HOJE.minusDays(1).toString())).andExpect(status().isBadRequest());
        como(joana, post("/api/agendamentos/{id}/cancelamentos", id)).andExpect(status().isOk());
        como(joana, get(rota, id).param("data", SEGUNDA.toString())).andExpect(status().isConflict());
    }

    private long ultimoAtendimento() {
        return jdbc.queryForObject("select max(id) from atendimento", Long.class);
    }

    /** Todos os inicios da grade de 15 minutos do dia, de 00:00 a 23:45. */
    private static List<LocalDateTime> quartosDeHora(LocalDate data) {
        List<LocalDateTime> inicios = new ArrayList<>();
        for (int minuto = 0; minuto < 24 * 60; minuto += 15) {
            inicios.add(data.atStartOfDay().plusMinutes(minuto));
        }
        return inicios;
    }
}
