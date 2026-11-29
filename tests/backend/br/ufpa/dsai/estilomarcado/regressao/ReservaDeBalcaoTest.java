package br.ufpa.dsai.estilomarcado.regressao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Reserva feita no balcao pela recepcao: o cliente avulso e identificado por
 * nome (e telefone opcional) ou por um cliente que ja reservou na filial,
 * nunca pelos dois ao mesmo tempo, e o horario passa pelas mesmas regras da
 * reserva online.
 */
class ReservaDeBalcaoTest extends CenarioDeAgenda {

    private Equipe centro;

    @BeforeEach
    void cenario() {
        centro = equipe("Centro");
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
