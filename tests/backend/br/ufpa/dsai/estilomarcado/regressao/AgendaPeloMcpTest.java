package br.ufpa.dsai.estilomarcado.regressao;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;

/**
 * O servidor MCP usa o mesmo nucleo da agenda: a consulta de horarios pelo
 * MCP e identica a consulta publica, e a reserva sem conta vira uma
 * pre-reserva que ocupa o horario para a web e para o proprio MCP.
 */
class AgendaPeloMcpTest extends CenarioDeAgenda {

    private static final String BASE = "/api/mcp/internal/filiais/{f}/servicos/{s}/horarios";

    private Equipe centro;
    private Servico escova;

    @BeforeEach
    void cenario() throws Exception {
        centro = equipe("Centro");
        escova = servico(centro.unidade(), "Escova", 45, 15, centro.ana());
        reservar(cliente("Joana"), centro, centro.ana(), SEGUNDA.atTime(10, 0)).andExpect(status().isCreated());
        como(centro.admin(), post("/api/unidades/{u}/bloqueios", centro.unidade().getId()),
                "{\"data\":\"" + SEGUNDA + "\",\"diaInteiro\":false,\"horaInicio\":\"15:00\",\"horaFim\":\"16:00\"}")
                .andExpect(status().isCreated());
    }

    @ParameterizedTest(name = "{0} em hoje + {1} dias")
    @CsvSource({"corte, 0", "corte, 4", "corte, 5", "escova, 4", "escova, 11", "corte, 60"})
    void horariosDoMcpSaoOsMesmosDaConsultaPublica(String nome, int dias) throws Exception {
        Servico servico = "corte".equals(nome) ? centro.corte() : escova;
        LocalDate data = HOJE.plusDays(dias);
        String publico = horarios(centro, servico, data, null).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString();
        String peloMcp = mcp(get(BASE, centro.unidade().getId(), servico.getId()).param("data", data.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(publico, peloMcp);
    }

    @Test
    void mcpListaSoFiliaisAtivas() throws Exception {
        Equipe norte = equipe("Norte");
        jdbc.update("update unidade set ativa=false where id=?", norte.unidade().getId());
        String peloMcp = mcp(get("/api/mcp/internal/filiais")).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString();
        assertTrue(peloMcp.contains("\"" + centro.unidade().getNome() + "\""), peloMcp);
        assertFalse(peloMcp.contains("\"Norte\""), peloMcp);
    }

    @Test
    void mcpRespeitaOHorizonteDe60Dias() throws Exception {
        mcp(get(BASE, centro.unidade().getId(), centro.corte().getId()).param("data", HOJE.plusDays(61).toString()))
                .andExpect(status().isBadRequest());
        mcp(get(BASE, centro.unidade().getId(), centro.corte().getId()).param("data", HOJE.minusDays(1).toString()))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest(name = "MCP consulta {0}: 404")
    @CsvSource({"servico inexistente", "servico de outra filial", "servico inativo", "filial inativa"})
    void mcpNaoConsultaForaDoCatalogo(String caso) throws Exception {
        Equipe norte = equipe("Norte");
        long filial = centro.unidade().getId();
        long servico = switch (caso) {
            case "servico inexistente" -> escova.getId() + 500;
            case "servico de outra filial" -> norte.corte().getId();
            default -> centro.corte().getId();
        };
        if ("servico inativo".equals(caso)) {
            jdbc.update("update servico set ativo=false where id=?", servico);
        }
        if ("filial inativa".equals(caso)) {
            jdbc.update("update unidade set ativa=false where id=?", filial);
        }
        mcp(get(BASE, filial, servico).param("data", SEGUNDA.toString())).andExpect(status().isNotFound());
    }

    @ParameterizedTest(name = "chave \"{0}\" e recusada")
    @CsvSource({"errada", "chave-mcp-da-regressa", "''"})
    void rotasDoMcpExigemAChaveDoServico(String chave) throws Exception {
        int resposta = mvc.perform(get(BASE, centro.unidade().getId(), centro.corte().getId())
                .param("data", SEGUNDA.toString()).header("X-MCP-Service-Key", chave))
                .andReturn().getResponse().getStatus();
        assertEquals(401, resposta);
    }

    @Test
    void mcpListaOsMesmosServicosAgendaveisDaVitrine() throws Exception {
        servico(centro.unidade(), "Sem profissional", 30, 0);
        String publico = mvc.perform(get("/api/unidades/{u}/servicos", centro.unidade().getId()))
                .andReturn().getResponse().getContentAsString();
        String peloMcp = mcp(get("/api/mcp/internal/filiais/{f}/servicos", centro.unidade().getId()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(publico, peloMcp);
        List<String> nomes = campo(mcp(get("/api/mcp/internal/filiais/{f}/servicos", centro.unidade().getId()))
                .andReturn(), "$[*].nome");
        assertFalse(nomes.contains("Sem profissional"));
    }

    @Test
    void reservaSemContaPeloMcpViraPreReservaQueOcupaOHorario() throws Exception {
        LocalDateTime inicio = SEGUNDA.atTime(11, 0);
        mcp(post("/api/mcp/internal/agendamentos").contentType(MediaType.APPLICATION_JSON)
                .content(pedido(escova, inicio))).andExpect(status().isOk());
        assertEquals(1, contar("select count(*) from pre_reserva where estado='ATIVA' and profissional_id=?",
                centro.ana().getId()));

        reservar(cliente("Pedro"), centro, centro.ana(), inicio).andExpect(status().isConflict());
        List<String> peloMcp = campo(mcp(get(BASE, centro.unidade().getId(), escova.getId())
                .param("data", SEGUNDA.toString())).andReturn(), "$.horarios[*].inicio");
        assertFalse(peloMcp.contains("2026-10-05T11:00:00"));
        mcp(post("/api/mcp/internal/agendamentos").contentType(MediaType.APPLICATION_JSON)
                .content(pedido(escova, inicio))).andExpect(status().isConflict());
    }

    @Test
    void preReservasSimultaneasPeloMcpOcupamUmaVez() throws Exception {
        List<Integer> respostas = Largada.disputar(6, i -> mcp(post("/api/mcp/internal/agendamentos")
                .contentType(MediaType.APPLICATION_JSON).content(pedido(escova, SEGUNDA.atTime(16, 0))))
                .andReturn().getResponse().getStatus());
        assertEquals(1, respostas.stream().filter(s -> s == 200).count(), respostas.toString());
        assertEquals(1, contar("select count(*) from agenda_ocupacao where ativa and origem_tipo='PRE_RESERVA'"));
    }

    private ResultActions mcp(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder requisicao)
            throws Exception {
        return mvc.perform(requisicao.header("X-MCP-Service-Key", CHAVE_MCP));
    }

    private String pedido(Servico servico, LocalDateTime inicio) {
        return "{\"filialId\":" + centro.unidade().getId() + ",\"servicoId\":" + servico.getId()
                + ",\"inicio\":\"" + inicio + "\",\"chaveIdempotencia\":\"" + UUID.randomUUID() + "\"}";
    }
}
