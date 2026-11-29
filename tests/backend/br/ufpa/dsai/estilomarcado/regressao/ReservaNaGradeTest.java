package br.ufpa.dsai.estilomarcado.regressao;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;

/**
 * A reserva so aceita um inicio que o motor ofereceria naquele momento: na
 * grade de 15 minutos, dentro do horizonte de 60 dias, na jornada e sem
 * sobrepor outra ocupacao. O reagendamento e a reserva de balcao seguem as
 * mesmas regras. No balcao, o cliente avulso e identificado por nome (e
 * telefone opcional) ou por um cliente que ja reservou na filial, nunca pelos
 * dois ao mesmo tempo.
 */
class ReservaNaGradeTest extends CenarioDeAgenda {

    private Equipe centro;
    private Usuario joana;
    private Usuario pedro;

    @BeforeEach
    void cenario() {
        centro = equipe("Centro");
        joana = cliente("Joana");
        pedro = cliente("Pedro");
    }

    @ParameterizedTest(name = "inicio {0} responde {1}")
    @CsvSource({
            "2026-10-05T09:00:00, 201",
            "2026-10-05T09:15:00, 201",
            "2026-10-05T11:30:00, 201",
            "2026-10-05T09:05:00, 400",
            "2026-10-05T09:14:59, 400",
            "2026-10-05T09:15:30, 400",
            "2026-10-05T11:45:00, 409",
            "2026-10-05T12:00:00, 409",
            "2026-10-05T08:45:00, 409",
            "2026-10-04T10:00:00, 409",
            "2026-11-30T09:00:00, 201",
            "2026-12-01T09:00:00, 400",
            "2026-09-30T10:00:00, 400"
    })
    void reservaAceitaSoInicioOferecidoPeloMotor(LocalDateTime inicio, int esperado) throws Exception {
        reservar(joana, centro, centro.ana(), inicio).andExpect(status().is(esperado));
        assertEquals(esperado == 201 ? 1 : 0, contar("select count(*) from atendimento"));
    }

    @Test
    void inicioNoInstanteAtualDeHojeAindaEAceito() throws Exception {
        reservar(joana, centro, centro.ana(), HOJE.atTime(9, 0)).andExpect(status().isCreated());
    }

    @Test
    void horarioOcupadoRespondeConflitoComCodigo() throws Exception {
        reservar(joana, centro, centro.ana(), SEGUNDA.atTime(10, 0)).andExpect(status().isCreated());
        reservar(pedro, centro, centro.ana(), SEGUNDA.atTime(10, 0))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("HORARIO_INDISPONIVEL"));
        reservar(pedro, centro, centro.ana(), SEGUNDA.atTime(9, 45)).andExpect(status().isConflict());
        reservar(pedro, centro, centro.ana(), SEGUNDA.atTime(10, 15)).andExpect(status().isConflict());
        reservar(pedro, centro, centro.ana(), SEGUNDA.atTime(10, 30)).andExpect(status().isCreated());
        reservar(pedro, centro, centro.bruno(), SEGUNDA.atTime(10, 0)).andExpect(status().isCreated());
        assertEquals(3, contar("select count(*) from atendimento"));
    }

    @Test
    void reservaSaiDaConsultaECancelamentoDevolve() throws Exception {
        long id = id(reservar(joana, centro, centro.ana(), SEGUNDA.atTime(10, 0))
                .andExpect(status().isCreated()).andReturn());
        List<String> ocupada = iniciosDaAna();
        assertFalse(ocupada.contains("2026-10-05T09:45:00"));
        assertFalse(ocupada.contains("2026-10-05T10:00:00"));
        assertFalse(ocupada.contains("2026-10-05T10:15:00"));
        assertTrue(ocupada.contains("2026-10-05T09:30:00"));
        assertTrue(ocupada.contains("2026-10-05T10:30:00"));
        assertEquals(26 - 3, ocupada.size());

        como(joana, post("/api/agendamentos/{id}/cancelamentos", id)).andExpect(status().isOk());
        assertEquals(26, iniciosDaAna().size());
        reservar(pedro, centro, centro.ana(), SEGUNDA.atTime(10, 0)).andExpect(status().isCreated());
    }

    @Test
    void intervaloDoServicoProtegeOHorarioSeguinte() throws Exception {
        Servico barba = servico(centro.unidade(), "Barba", 30, 15, centro.ana());
        reservar(joana, centro, barba, centro.ana(), SEGUNDA.atTime(10, 0), UUID.randomUUID())
                .andExpect(status().isCreated());
        reservar(pedro, centro, centro.ana(), SEGUNDA.atTime(10, 30)).andExpect(status().isConflict());
        reservar(pedro, centro, centro.ana(), SEGUNDA.atTime(10, 45)).andExpect(status().isCreated());
        reservar(pedro, centro, barba, centro.ana(), SEGUNDA.atTime(9, 15), UUID.randomUUID())
                .andExpect(status().isCreated());
        reservar(joana, centro, centro.ana(), SEGUNDA.atTime(9, 30)).andExpect(status().isConflict());
    }

    @Test
    void ultimoServicoDoTurnoPodeTerIntervaloAlemDaJornada() throws Exception {
        Servico barba = servico(centro.unidade(), "Barba", 30, 30, centro.ana());
        reservar(joana, centro, barba, centro.ana(), SEGUNDA.atTime(11, 30), UUID.randomUUID())
                .andExpect(status().isCreated());
    }

    @ParameterizedTest(name = "reagendar para {0} responde {1}")
    @CsvSource({
            "2026-10-05T14:00:00, 200",
            "2026-10-05T09:30:00, 200",
            "2026-10-05T14:10:00, 400",
            "2026-12-01T09:00:00, 400",
            "2026-10-05T12:30:00, 409",
            "2026-10-05T11:00:00, 409",
            "2026-10-05T10:45:00, 409"
    })
    void reagendamentoSegueAsMesmasRegras(LocalDateTime destino, int esperado) throws Exception {
        long id = id(reservar(joana, centro, centro.ana(), SEGUNDA.atTime(10, 0))
                .andExpect(status().isCreated()).andReturn());
        reservar(pedro, centro, centro.ana(), SEGUNDA.atTime(11, 0)).andExpect(status().isCreated());

        como(joana, patch("/api/agendamentos/{id}/reagendamento", id), "{\"inicio\":\"" + destino + "\"}")
                .andExpect(status().is(esperado));

        LocalDateTime gravado = jdbc.queryForObject("select inicio from atendimento where id=?",
                LocalDateTime.class, id);
        assertEquals(esperado == 200 ? destino : SEGUNDA.atTime(10, 0), gravado);
    }

    @Test
    void reagendamentoLiberaOHorarioDeOrigem() throws Exception {
        long id = id(reservar(joana, centro, centro.ana(), SEGUNDA.atTime(10, 0))
                .andExpect(status().isCreated()).andReturn());
        como(joana, patch("/api/agendamentos/{id}/reagendamento", id), "{\"inicio\":\"2026-10-05T15:00:00\"}")
                .andExpect(status().isOk());
        assertTrue(iniciosDaAna().contains("2026-10-05T10:00:00"));
        assertFalse(iniciosDaAna().contains("2026-10-05T15:00:00"));
        reservar(pedro, centro, centro.ana(), SEGUNDA.atTime(10, 0)).andExpect(status().isCreated());
    }

    @Test
    void reagendarParaOProprioHorarioNaoMudaNada() throws Exception {
        long id = id(reservar(joana, centro, centro.ana(), SEGUNDA.atTime(10, 0))
                .andExpect(status().isCreated()).andReturn());
        como(joana, patch("/api/agendamentos/{id}/reagendamento", id), "{\"inicio\":\"2026-10-05T10:00:00\"}")
                .andExpect(status().isOk());
        assertEquals(1, contar("select count(*) from agendamento_evento where atendimento_id=?", id));
    }

    private List<String> iniciosDaAna() throws Exception {
        return inicios(centro, centro.corte(), SEGUNDA, centro.ana());
    }

    @ParameterizedTest(name = "dados {0} respondem {1}")
    @CsvSource(delimiter = ';', value = {
            "\"clienteNome\":\"Ze\"; 201",
            "\"clienteNome\":\"  Maria da Silva  \",\"clienteTelefone\":\"91999990000\"; 201",
            "\"clienteNome\":\"Z\"; 400",
            "\"clienteNome\":\"   \"; 400",
            "\"clienteNome\":\"Maria\",\"clienteTelefone\":\"123456789012345678901\"; 400",
            "\"clienteNome\":\"Maria\",\"clienteId\":1; 400",
            "\"clienteId\":1,\"clienteTelefone\":\"91999990000\"; 400"
    })
    void dadosDoClienteAvulso(String cliente, int esperado) throws Exception {
        balcao(cliente, "2026-10-05T09:00:00").andExpect(status().is(esperado));
        assertEquals(esperado == 201 ? 1 : 0, contar("select count(*) from atendimento"));
    }

    @Test
    void nomeLongoDemaisERecusado() throws Exception {
        balcao("\"clienteNome\":\"" + "a".repeat(121) + "\"", "2026-10-05T09:00:00").andExpect(status().isBadRequest());
        balcao("\"clienteNome\":\"" + "a".repeat(120) + "\"", "2026-10-05T09:00:00").andExpect(status().isCreated());
    }

    @Test
    void clienteAvulsoNaoTemContaEEntraNaListaDaFilial() throws Exception {
        balcao("\"clienteNome\":\"  Maria da Silva  \",\"clienteTelefone\":\"91999990000\"", "2026-10-05T09:00:00")
                .andExpect(status().isCreated());
        var cliente = jdbc.queryForMap("select nome, telefone_contato, usuario_id from cliente");
        assertEquals("Maria da Silva", cliente.get("nome"));
        assertEquals("91999990000", cliente.get("telefone_contato"));
        assertNull(cliente.get("usuario_id"));
        List<String> nomes = campo(como(centro.recepcao(), get("/api/unidades/{u}/clientes", centro.unidade().getId()))
                .andReturn(), "$[*].nome");
        assertEquals(List.of("Maria da Silva"), nomes);
    }

    @Test
    void clienteQueJaReservouPodeSerEscolhidoDeNovo() throws Exception {
        long primeira = id(balcao("\"clienteNome\":\"Maria\"", "2026-10-05T09:00:00")
                .andExpect(status().isCreated()).andReturn());
        Long cliente = jdbc.queryForObject("select cliente_id from atendimento where id=?", Long.class, primeira);
        balcao("\"clienteId\":" + cliente, "2026-10-05T10:00:00").andExpect(status().isCreated());
        balcao("\"clienteId\":" + (cliente + 500), "2026-10-05T11:00:00").andExpect(status().isNotFound());
        assertEquals(1, contar("select count(*) from cliente"));
        assertEquals(2, contar("select count(*) from atendimento where cliente_id=?", cliente));
    }

    @Test
    void balcaoSegueAsMesmasRegrasDeHorario() throws Exception {
        balcao("\"clienteNome\":\"Maria\"", "2026-10-05T09:00:00").andExpect(status().isCreated());
        balcao("\"clienteNome\":\"Joao\"", "2026-10-05T09:15:00").andExpect(status().isConflict());
        balcao("\"clienteNome\":\"Joao\"", "2026-10-05T09:10:00").andExpect(status().isBadRequest());
        balcao("\"clienteNome\":\"Joao\"", "2026-12-01T09:00:00").andExpect(status().isBadRequest());
        balcao("\"clienteNome\":\"Joao\"", "2026-10-05T12:00:00").andExpect(status().isConflict());
        assertEquals(1, contar("select count(*) from cliente"));
    }

    private ResultActions balcao(String cliente, String inicio) throws Exception {
        return como(centro.recepcao(), post("/api/unidades/{u}/agendamentos", centro.unidade().getId())
                .header("Idempotency-Key", UUID.randomUUID().toString()), "{\"servicoId\":" + centro.corte().getId()
                + ",\"profissionalId\":" + centro.ana().getId() + ",\"inicio\":\"" + inicio + "\"," + cliente + "}");
    }
}
