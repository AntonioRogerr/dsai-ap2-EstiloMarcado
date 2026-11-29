package br.ufpa.dsai.estilomarcado.regressao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

import br.ufpa.dsai.estilomarcado.agendamento.AgendamentoConflitoException;
import br.ufpa.dsai.estilomarcado.agendamento.PreReservaService;
import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;

/**
 * Reserva, pre-reserva do checkout, reagendamento e mudancas de regra
 * disputam a mesma agenda. Nenhuma combinacao deixa duas ocupacoes ativas no
 * mesmo periodo nem apaga um atendimento futuro.
 */
class DisputaPelaAgendaTest extends CenarioDeAgenda {

    private static final LocalDateTime DEZ = SEGUNDA.atTime(10, 0);

    @Autowired PreReservaService preReservas;

    private Equipe centro;
    private Usuario joana;
    private Usuario pedro;

    @BeforeEach
    void cenario() {
        centro = equipe("Centro");
        joana = cliente("Joana");
        pedro = cliente("Pedro");
    }

    @Test
    void preReservaOcupaOHorarioParaAReservaEParaAConsulta() throws Exception {
        Servico escova = servico(centro.unidade(), "Escova", 30, 0, centro.ana());
        PreReservaService.Criada hold = preReservar(escova, DEZ);
        assertEquals(centro.ana().getId(), hold.profissionalId());

        List<String> inicios = campo(horarios(centro, centro.corte(), SEGUNDA, centro.ana()).andReturn(),
                "$.horarios[*].inicio");
        assertFalse(inicios.contains("2026-10-05T10:00:00"));
        reservar(joana, centro, centro.ana(), DEZ).andExpect(status().isConflict());
        reservar(joana, centro, centro.bruno(), DEZ).andExpect(status().isCreated());
    }

    @Test
    void preReservaEscolheOProximoProfissionalLivreEDepoisRecusa() throws Exception {
        reservar(joana, centro, centro.ana(), DEZ).andExpect(status().isCreated());
        assertEquals(centro.bruno().getId(), preReservar(centro.corte(), DEZ).profissionalId());
        AgendamentoConflitoException erro = assertThrows(AgendamentoConflitoException.class,
                () -> preReservar(centro.corte(), DEZ));
        assertEquals("HORARIO_INDISPONIVEL", erro.getCodigo());
        assertEquals(2, contar("select count(*) from agenda_ocupacao where ativa"));
    }

    @Test
    void preReservaExpiradaDevolveOHorario() throws Exception {
        Servico escova = servico(centro.unidade(), "Escova", 30, 0, centro.ana());
        PreReservaService.Criada hold = preReservar(escova, DEZ);
        jdbc.update("update pre_reserva set criado_em=clock_timestamp()-interval '20 minutes', "
                + "expira_em=clock_timestamp()-interval '10 minutes' where id=?", hold.id());

        reservar(joana, centro, centro.ana(), DEZ).andExpect(status().isCreated());
        assertEquals("EXPIRADA", jdbc.queryForObject("select estado from pre_reserva where id=?", String.class,
                hold.id()));
        assertEquals(1, contar("select count(*) from agenda_ocupacao where ativa"));
    }

    @Test
    void reservasEPreReservasSimultaneasOcupamUmaVez() throws Exception {
        Servico escova = servico(centro.unidade(), "Escova", 30, 0, centro.ana());
        List<Boolean> ganhou = Largada.disputar(8, i -> {
            if (i % 2 == 0) {
                return reservar(i < 4 ? joana : pedro, centro, escova, centro.ana(), DEZ, UUID.randomUUID())
                        .andReturn().getResponse().getStatus() == 201;
            }
            try {
                preReservar(escova, DEZ);
                return true;
            } catch (AgendamentoConflitoException perdeu) {
                return false;
            }
        });
        assertEquals(1, ganhou.stream().filter(Boolean::booleanValue).count(), ganhou.toString());
        assertEquals(1, contar("select count(*) from agenda_ocupacao where ativa"));
    }

    @ParameterizedTest(name = "bloqueio {0}-{1} responde {2}")
    @CsvSource({"09:30, 10:30, 409", "10:15, 10:45, 409", "09:00, 10:00, 201", "10:30, 11:00, 201"})
    void bloqueioQueAtingeAtendimentoFuturoERecusado(String inicio, String fim, int esperado) throws Exception {
        reservar(joana, centro, centro.ana(), DEZ).andExpect(status().isCreated());
        como(centro.admin(), post("/api/unidades/{u}/bloqueios", centro.unidade().getId()),
                "{\"profissionalId\":" + centro.ana().getId() + ",\"data\":\"" + SEGUNDA + "\",\"diaInteiro\":false,"
                        + "\"horaInicio\":\"" + inicio + "\",\"horaFim\":\"" + fim + "\"}")
                .andExpect(status().is(esperado));
        assertEquals(1, contar("select count(*) from agenda_ocupacao where ativa"));
        assertEquals(esperado == 201 ? 1 : 0, contar("select count(*) from bloqueio_agenda"));
    }

    @Test
    void regrasQueFechamODiaDoAtendimentoSaoRecusadas() throws Exception {
        reservar(joana, centro, centro.ana(), DEZ).andExpect(status().isCreated());
        Long u = centro.unidade().getId();
        Long ana = centro.ana().getId();
        como(centro.admin(), post("/api/unidades/{u}/bloqueios", u),
                "{\"data\":\"" + SEGUNDA + "\",\"diaInteiro\":true}").andExpect(status().isConflict());
        como(centro.admin(), post("/api/unidades/{u}/feriados", u),
                "{\"data\":\"" + SEGUNDA + "\",\"nome\":\"Feriado\"}").andExpect(status().isConflict());
        como(centro.contaAna(), post("/api/profissionais/me/excecoes"),
                "{\"data\":\"" + SEGUNDA + "\",\"tipo\":\"FOLGA\"}").andExpect(status().isConflict());
        como(centro.admin(), post("/api/unidades/{u}/profissionais/{p}/afastamentos", u, ana),
                "{\"dataInicio\":\"" + SEGUNDA + "\",\"dataFim\":\"" + SEGUNDA + "\",\"tipo\":\"LICENCA\"}")
                .andExpect(status().isConflict());
        como(centro.admin(), put("/api/unidades/{u}/profissionais/{p}/jornada", u, ana),
                "{\"intervalos\":[{\"diaSemana\":2,\"horaInicio\":\"09:00\",\"horaFim\":\"12:00\"}]}")
                .andExpect(status().isConflict());
        assertEquals(1, contar("select count(*) from agenda_ocupacao where ativa"));
        assertEquals(12, contar("select count(*) from jornada_intervalo where profissional_id=?", ana));
    }

    @Test
    void bloqueioEReservaSimultaneosNaoConvivemNoMesmoHorario() throws Exception {
        for (int rodada = 0; rodada < 4; rodada++) {
            LocalDateTime inicio = SEGUNDA.plusDays(rodada).atTime(15, 0);
            Usuario cliente = rodada % 2 == 0 ? joana : pedro;
            Largada.disputar(2, i -> i == 0
                    ? reservar(cliente, centro, centro.ana(), inicio).andReturn().getResponse().getStatus()
                    : como(centro.admin(), post("/api/unidades/{u}/bloqueios", centro.unidade().getId()),
                            "{\"profissionalId\":" + centro.ana().getId() + ",\"data\":\"" + inicio.toLocalDate()
                                    + "\",\"diaInteiro\":false,\"horaInicio\":\"15:00\",\"horaFim\":\"16:00\"}")
                            .andReturn().getResponse().getStatus());
            int atendimentos = contar("select count(*) from atendimento where inicio=?", inicio);
            int bloqueios = contar("select count(*) from bloqueio_agenda where data=?", inicio.toLocalDate());
            assertEquals(1, atendimentos + bloqueios, "rodada " + rodada);
        }
    }

    @Test
    void feriadoEReservasSimultaneosNaoConvivemNoMesmoDia() throws Exception {
        for (int rodada = 0; rodada < 3; rodada++) {
            LocalDate dia = SEGUNDA.plusWeeks(rodada + 1);
            List<Integer> respostas = Largada.disputar(3, i -> i == 0
                    ? como(centro.admin(), post("/api/unidades/{u}/feriados", centro.unidade().getId()),
                            "{\"data\":\"" + dia + "\",\"nome\":\"Feriado " + i + "\"}").andReturn().getResponse()
                            .getStatus()
                    : reservar(i == 1 ? joana : pedro, centro, i == 1 ? centro.ana() : centro.bruno(),
                            dia.atTime(9, 0)).andReturn().getResponse().getStatus());
            int feriados = contar("select count(*) from feriado where data=?", dia);
            int atendimentos = contar("select count(*) from atendimento where inicio::date=?", dia);
            assertTrue(feriados == 0 || atendimentos == 0, "rodada " + rodada + ": " + respostas);
            assertEquals(feriados == 1 ? 201 : 409, respostas.getFirst(), respostas.toString());
            assertEquals(feriados == 1 ? 0 : 2, atendimentos, respostas.toString());
        }
    }

    @Test
    void doisReagendamentosParaOMesmoDestinoSoUmVence() throws Exception {
        long daJoana = id(reservar(joana, centro, centro.ana(), DEZ).andExpect(status().isCreated()).andReturn());
        long doPedro = id(reservar(pedro, centro, centro.ana(), DEZ.plusHours(1))
                .andExpect(status().isCreated()).andReturn());
        List<Integer> respostas = Largada.disputar(2, i -> como(i == 0 ? joana : pedro,
                patch("/api/agendamentos/{id}/reagendamento", i == 0 ? daJoana : doPedro),
                "{\"inicio\":\"2026-10-05T15:00:00\"}").andReturn().getResponse().getStatus());
        assertEquals(1, respostas.stream().filter(s -> s == 200).count(), respostas.toString());
        assertTrue(respostas.contains(409), respostas.toString());
        assertEquals(1, contar("select count(*) from atendimento where inicio='2026-10-05T15:00:00'"));
        assertEquals(2, contar("select count(*) from agenda_ocupacao where ativa"));
    }

    private PreReservaService.Criada preReservar(Servico servico, LocalDateTime inicio) {
        return preReservas.criar(new PreReservaService.Pedido(centro.unidade().getId(), servico.getId(), inicio),
                UUID.randomUUID().toString());
    }
}
