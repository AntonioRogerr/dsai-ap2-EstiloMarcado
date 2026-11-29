package br.ufpa.dsai.estilomarcado.regressao;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import br.ufpa.dsai.estilomarcado.agendamento.PreReservaService;
import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Quem pode reservar e com que dados: so contas ativas, o cliente definido
 * pela sessao, a chave de idempotencia por conta e por pedido, e o checkout
 * da pre-reserva consumido uma vez, so pelo cliente e nas condicoes da
 * pre-reserva.
 */
class ContasChavesECheckoutTest extends CenarioDeAgenda {

    @Autowired PreReservaService preReservas;

    private Equipe centro;
    private Usuario joana;

    @BeforeEach
    void cenario() {
        centro = equipe("Centro");
        joana = cliente("Joana");
    }

    @ParameterizedTest(name = "conta {0} nao reserva")
    @CsvSource({"PENDENTE", "BLOQUEADA", "DESATIVADA"})
    void contaQueNaoEstaAtivaNaoReserva(String estado) throws Exception {
        jdbc.update("update usuario set estado=? where id=?", estado, joana.getId());
        reservar(joana, centro, centro.ana(), SEGUNDA.atTime(9, 0)).andExpect(status().isForbidden());
        jdbc.update("update usuario set estado=? where id=?", estado, centro.recepcao().getId());
        reservar(centro.recepcao(), centro, centro.ana(), SEGUNDA.atTime(9, 0)).andExpect(status().isForbidden());
        assertEquals(0, contar("select count(*) from atendimento"));
    }

    @ParameterizedTest(name = "Idempotency-Key \"{0}\" responde 400")
    @CsvSource({"abc", "123", "''"})
    void chaveDeIdempotenciaPrecisaSerUuid(String chave) throws Exception {
        como(joana, post("/api/unidades/{u}/agendamentos", centro.unidade().getId()).header("Idempotency-Key", chave),
                corpo(centro.ana().getId(), "2026-10-05T09:00:00")).andExpect(status().isBadRequest());
        como(joana, post("/api/unidades/{u}/agendamentos", centro.unidade().getId()),
                corpo(centro.ana().getId(), "2026-10-05T09:00:00")).andExpect(status().isBadRequest());
        assertEquals(0, contar("select count(*) from atendimento"));
    }

    @Test
    void mesmaChaveDevolveAMesmaReservaEOutroPedidoEhRecusado() throws Exception {
        UUID chave = UUID.randomUUID();
        long primeira = id(reservar(joana, centro, centro.corte(), centro.ana(), SEGUNDA.atTime(9, 0), chave)
                .andExpect(status().isCreated()).andReturn());
        long repetida = id(reservar(joana, centro, centro.corte(), centro.ana(), SEGUNDA.atTime(9, 0), chave)
                .andExpect(status().isCreated()).andReturn());
        assertEquals(primeira, repetida);
        reservar(joana, centro, centro.corte(), centro.ana(), SEGUNDA.atTime(10, 0), chave)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CHAVE_IDEMPOTENCIA_REUTILIZADA"));
        Equipe norte = equipe("Norte");
        reservar(joana, norte, norte.corte(), norte.ana(), SEGUNDA.atTime(9, 0), chave)
                .andExpect(status().isConflict());
        assertEquals(1, contar("select count(*) from atendimento"));
    }

    @Test
    void chaveEhDeCadaConta() throws Exception {
        UUID chave = UUID.randomUUID();
        reservar(joana, centro, centro.corte(), centro.ana(), SEGUNDA.atTime(9, 0), chave)
                .andExpect(status().isCreated());
        reservar(cliente("Pedro"), centro, centro.corte(), centro.ana(), SEGUNDA.atTime(10, 0), chave)
                .andExpect(status().isCreated());
        assertEquals(2, contar("select count(*) from atendimento"));
    }

    @Test
    void clienteNaoEscolheOutroClienteNaReserva() throws Exception {
        como(joana, post("/api/unidades/{u}/agendamentos", centro.unidade().getId())
                .header("Idempotency-Key", UUID.randomUUID().toString()),
                "{\"servicoId\":" + centro.corte().getId() + ",\"profissionalId\":" + centro.ana().getId()
                        + ",\"inicio\":\"2026-10-05T09:00:00\",\"clienteNome\":\"Outra pessoa\"}")
                .andExpect(status().isBadRequest());
        assertEquals(0, contar("select count(*) from atendimento"));
    }

    @Test
    void equipeInformaUmClienteDaPropriaFilial() throws Exception {
        String rota = "/api/unidades/{u}/agendamentos";
        String semCliente = corpo(centro.ana().getId(), "2026-10-05T09:00:00");
        como(centro.recepcao(), post(rota, centro.unidade().getId())
                .header("Idempotency-Key", UUID.randomUUID().toString()), semCliente).andExpect(status().isBadRequest());

        long reservaDaJoana = id(reservar(joana, centro, centro.ana(), SEGUNDA.atTime(10, 0))
                .andExpect(status().isCreated()).andReturn());
        Long clienteDaJoana = jdbc.queryForObject("select cliente_id from atendimento where id=?", Long.class,
                reservaDaJoana);
        String comId = semCliente.replace("}", ",\"clienteId\":" + clienteDaJoana + "}");
        como(centro.recepcao(), post(rota, centro.unidade().getId())
                .header("Idempotency-Key", UUID.randomUUID().toString()), comId).andExpect(status().isCreated());

        Equipe norte = equipe("Norte");
        como(norte.recepcao(), post(rota, norte.unidade().getId())
                .header("Idempotency-Key", UUID.randomUUID().toString()),
                corpoNorte(norte, clienteDaJoana)).andExpect(status().isNotFound());
        assertEquals(2, contar("select count(*) from atendimento"));
    }

    @Test
    void checkoutConsomeAPreReservaUmaVezSoPeloCliente() throws Exception {
        PreReservaService.Criada hold = preReservas.criar(new PreReservaService.Pedido(centro.unidade().getId(),
                centro.corte().getId(), SEGUNDA.atTime(11, 0)), UUID.randomUUID().toString());
        String token = "{\"token\":\"" + hold.checkoutUrl().split("#t=")[1] + "\"}";

        mvc.perform(post("/api/checkout/pre-reservas/consulta").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(token)).andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("ATIVA"));
        mvc.perform(post("/api/checkout/pre-reservas/confirmacoes").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(token)).andExpect(status().isUnauthorized());
        como(centro.recepcao(), post("/api/checkout/pre-reservas/confirmacoes"), token)
                .andExpect(status().isForbidden());

        como(joana, post("/api/checkout/pre-reservas/confirmacoes"), token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profissionalId").value(hold.profissionalId()))
                .andExpect(jsonPath("$.inicio").value("2026-10-05T11:00:00"));
        como(joana, post("/api/checkout/pre-reservas/confirmacoes"), token)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("PRE_RESERVA_CONSUMIDA"));
        assertEquals(1, contar("select count(*) from atendimento"));
        assertEquals(1, contar("select count(*) from agenda_ocupacao where ativa"));
    }

    @Test
    void checkoutRecusaPreReservaExpiradaETokenDesconhecido() throws Exception {
        PreReservaService.Criada hold = preReservas.criar(new PreReservaService.Pedido(centro.unidade().getId(),
                centro.corte().getId(), SEGUNDA.atTime(14, 0)), UUID.randomUUID().toString());
        jdbc.update("update pre_reserva set criado_em=clock_timestamp()-interval '20 minutes', "
                + "expira_em=clock_timestamp()-interval '5 minutes' where id=?", hold.id());
        como(joana, post("/api/checkout/pre-reservas/confirmacoes"),
                "{\"token\":\"" + hold.checkoutUrl().split("#t=")[1] + "\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("PRE_RESERVA_EXPIRADA"));
        como(joana, post("/api/checkout/pre-reservas/confirmacoes"), "{\"token\":\"curto\"}")
                .andExpect(status().isNotFound());
        assertEquals(0, contar("select count(*) from atendimento"));
        reservar(joana, centro, centro.ana(), SEGUNDA.atTime(14, 0)).andExpect(status().isCreated());
    }

    @Test
    void checkoutRecusaPreReservaCujoServicoMudou() throws Exception {
        PreReservaService.Criada hold = preReservas.criar(new PreReservaService.Pedido(centro.unidade().getId(),
                centro.corte().getId(), SEGUNDA.atTime(11, 0)), UUID.randomUUID().toString());
        jdbc.update("update servico set duracao_minutos=45 where id=?", centro.corte().getId());
        como(joana, post("/api/checkout/pre-reservas/confirmacoes"),
                "{\"token\":\"" + hold.checkoutUrl().split("#t=")[1] + "\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("PRE_RESERVA_ALTERADA"));
        assertEquals(0, contar("select count(*) from atendimento"));
    }

    private String corpo(Long profissionalId, String inicio) {
        return "{\"servicoId\":" + centro.corte().getId() + ",\"profissionalId\":" + profissionalId
                + ",\"inicio\":\"" + inicio + "\"}";
    }

    private static String corpoNorte(Equipe norte, Long clienteId) {
        return "{\"servicoId\":" + norte.corte().getId() + ",\"profissionalId\":" + norte.ana().getId()
                + ",\"inicio\":\"2026-10-05T09:00:00\",\"clienteId\":" + clienteId + "}";
    }
}
