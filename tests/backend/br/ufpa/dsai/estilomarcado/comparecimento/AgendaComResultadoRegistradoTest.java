package br.ufpa.dsai.estilomarcado.comparecimento;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * O que os autores da AP1 pediram para nao quebrar, com resultados de
 * comparecimento na agenda. Pedro reservou com a Ana as 10:00 de segunda
 * (30 min) e Joana esta na lista de espera da Ana para 10:00-11:00. O relogio
 * chega as 10:05, quando a recepcao registra o resultado do Pedro: o horario
 * dele continua ocupado em todos os caminhos que reservam.
 */
class AgendaComResultadoRegistradoTest extends CenarioDeComparecimento {

    private static final LocalDateTime DEZ_HORAS = SEGUNDA.atTime(10, 0);
    private static final String DEZ_E_QUINZE = "2026-10-05T10:15:00";
    private static final String DEZ_E_MEIA = "2026-10-05T10:30:00";

    private Equipe centro;
    private Usuario pedro;
    private Usuario joana;
    private UUID chaveDaReserva;
    private long reserva;
    private long solicitacao;

    @BeforeEach
    void manha() throws Exception {
        centro = equipe("Centro");
        pedro = cliente("Pedro");
        joana = cliente("Joana");
        chaveDaReserva = UUID.randomUUID();
        reserva = id(reservar(pedro, centro, centro.corte(), centro.ana(), DEZ_HORAS, chaveDaReserva)
                .andExpect(status().isCreated()).andReturn());
        solicitacao = id(como(joana, post("/api/unidades/{u}/lista-espera", centro.unidade().getId()),
                "{\"servicoId\":" + centro.corte().getId() + ",\"profissionalId\":" + centro.ana().getId()
                        + ",\"dataInicio\":\"" + SEGUNDA + "\",\"dataFim\":\"" + SEGUNDA
                        + "\",\"horaInicio\":\"10:00\",\"horaFim\":\"11:00\"}")
                .andExpect(status().isCreated()).andReturn());
        chegarEm(DEZ_HORAS.plusMinutes(5));
    }

    @ParameterizedTest(name = "consulta publica depois de {0}")
    @ValueSource(strings = {"REALIZADO", "NAO_COMPARECEU"})
    void consultaPublicaNaoOfereceOHorarioOcupado(String resultado) throws Exception {
        registrarResultado(resultado);
        List<String> daAna = inicios(centro, centro.corte(), SEGUNDA, centro.ana());
        assertFalse(daAna.contains(DEZ_E_QUINZE), daAna.toString());
        assertTrue(daAna.contains(DEZ_E_MEIA), daAna.toString());
        assertTrue(inicios(centro, centro.corte(), SEGUNDA, centro.bruno()).contains(DEZ_E_QUINZE));
    }

    @ParameterizedTest(name = "MCP igual a consulta publica depois de {0}")
    @ValueSource(strings = {"REALIZADO", "NAO_COMPARECEU"})
    void consultaPeloMcpContinuaIgualAPublica(String resultado) throws Exception {
        registrarResultado(resultado);
        String publico = horarios(centro, centro.corte(), SEGUNDA, null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String peloMcp = mcp(get("/api/mcp/internal/filiais/{f}/servicos/{s}/horarios",
                centro.unidade().getId(), centro.corte().getId()).param("data", SEGUNDA.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(publico, peloMcp);
    }

    @ParameterizedTest(name = "reserva pela web sobre {0}")
    @ValueSource(strings = {"REALIZADO", "NAO_COMPARECEU"})
    void reservaPelaWebNaoSobrepoe(String resultado) throws Exception {
        registrarResultado(resultado);
        reservar(cliente("Rita"), centro, centro.ana(), DEZ_HORAS.plusMinutes(15))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("HORARIO_INDISPONIVEL"));
        reservar(centro.recepcao(), centro, centro.ana(), DEZ_HORAS.plusMinutes(15))
                .andExpect(status().isConflict());
        reservar(cliente("Rita"), centro, centro.ana(), DEZ_HORAS.plusMinutes(30)).andExpect(status().isCreated());
    }

    @ParameterizedTest(name = "pre-reserva pelo MCP sobre {0}")
    @ValueSource(strings = {"REALIZADO", "NAO_COMPARECEU"})
    void preReservaPeloMcpNaoSobrepoe(String resultado) throws Exception {
        registrarResultado(resultado);
        mcp(post("/api/mcp/internal/agendamentos").contentType(MediaType.APPLICATION_JSON)
                .content(preReserva(DEZ_E_QUINZE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profissionalId").value(centro.bruno().getId()));
        mcp(post("/api/mcp/internal/agendamentos").contentType(MediaType.APPLICATION_JSON)
                .content(preReserva(DEZ_E_QUINZE))).andExpect(status().isConflict());
        assertEquals(0, contar("select count(*) from pre_reserva where profissional_id=?", centro.ana().getId()));
        assertEquals(1, contar("select count(*) from pre_reserva where estado='ATIVA'"));
    }

    @ParameterizedTest(name = "encaixe da lista de espera sobre {0}")
    @ValueSource(strings = {"REALIZADO", "NAO_COMPARECEU"})
    void encaixeDaRecepcaoNaoUsaOHorarioDoAtendimentoRegistrado(String resultado) throws Exception {
        registrarResultado(resultado);
        encaixar(DEZ_E_QUINZE).andExpect(status().isConflict());
        assertEquals("ATIVA", jdbc.queryForObject("select status from lista_espera where id=?", String.class,
                solicitacao));
        encaixar(DEZ_E_MEIA).andExpect(status().isCreated());
        assertEquals("ATENDIDA", jdbc.queryForObject("select status from lista_espera where id=?", String.class,
                solicitacao));
    }

    @Test
    void ofertaDaListaDeEsperaSobreUmaFaltaERecusadaNaAceitacao() throws Exception {
        registrarResultado("NAO_COMPARECEU");
        long oferta = jdbc.queryForObject("""
                insert into lista_espera_oferta(lista_espera_id,profissional_id,inicio,fuso_horario,expira_em)
                values (?,?,?,?,?) returning id
                """, Long.class, solicitacao, centro.ana().getId(), LocalDateTime.parse(DEZ_E_QUINZE),
                "America/Sao_Paulo", java.sql.Timestamp.from(RELOGIO.instant().plusSeconds(900)));
        como(joana, post("/api/me/lista-espera/{id}/ofertas/{oferta}/aceitacoes", solicitacao, oferta)
                .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isConflict());
        assertEquals(1, contar("select count(*) from atendimento"));
    }

    @Test
    void correcaoDoResultadoMantemOHorarioOcupado() throws Exception {
        registrarResultado("NAO_COMPARECEU");
        corrigir(centro.recepcao(), reserva, "REALIZADO", "chegou atrasado").andExpect(status().isOk());
        assertFalse(inicios(centro, centro.corte(), SEGUNDA, centro.ana()).contains(DEZ_E_QUINZE));
        reservar(cliente("Rita"), centro, centro.ana(), DEZ_HORAS.plusMinutes(15)).andExpect(status().isConflict());
    }

    @ParameterizedTest(name = "reagendar depois de {0}")
    @ValueSource(strings = {"REALIZADO", "NAO_COMPARECEU"})
    void atendimentoRegistradoNaoEReagendado(String resultado) throws Exception {
        registrarResultado(resultado);
        como(pedro, patch("/api/agendamentos/{id}/reagendamento", reserva), "{\"inicio\":\"2026-10-06T10:00:00\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AGENDAMENTO_INICIADO"));
        como(pedro, get("/api/agendamentos/{id}/horarios-reagendamento", reserva).param("data", "2026-10-06"))
                .andExpect(status().isConflict());
        assertEquals(DEZ_HORAS, jdbc.queryForObject("select inicio from atendimento where id=?",
                LocalDateTime.class, reserva));
    }

    @Test
    void reenviarAReservaOriginalNaoCriaOutraNemDesfazORegistro() throws Exception {
        registrarResultado("REALIZADO");
        RELOGIO.reiniciar();
        reservar(pedro, centro, centro.corte(), centro.ana(), DEZ_HORAS, chaveDaReserva)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(reserva));
        assertEquals(1, contar("select count(*) from atendimento"));
        assertEquals("REALIZADO", statusGravado(reserva));
    }

    @Test
    void clienteVeOResultadoNoDetalheENaListagemFiltrada() throws Exception {
        registrarResultado("NAO_COMPARECEU");
        como(pedro, get("/api/agendamentos/{id}", reserva))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NAO_COMPARECEU"))
                .andExpect(jsonPath("$.clienteId").doesNotExist())
                .andExpect(jsonPath("$.pendenteRegistro").value(false));
        meus("NAO_COMPARECEU").andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(reserva));
        meus("AGENDADO").andExpect(jsonPath("$.length()").value(0));
        meus("REALIZADO").andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void painelDoClienteMandaOAtendimentoRegistradoParaOHistorico() throws Exception {
        long futura = reserva(pedro, centro, centro.ana(), SEGUNDA.atTime(15, 0));
        registrarResultado("REALIZADO");
        como(pedro, get("/api/me/painel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.proximo.id").value(futura))
                .andExpect(jsonPath("$.proximos.length()").value(1))
                .andExpect(jsonPath("$.historico.length()").value(1))
                .andExpect(jsonPath("$.historico[0].id").value(reserva))
                .andExpect(jsonPath("$.historico[0].status").value("REALIZADO"))
                .andExpect(jsonPath("$.resumo.proximosAtivos").value(1))
                .andExpect(jsonPath("$.resumo.cancelados").value(0));
    }

    @Test
    void painelDoClienteMarcaOAtendimentoPassadoSemRegistroComoPendente() throws Exception {
        como(pedro, get("/api/me/painel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.historico[0].id").value(reserva))
                .andExpect(jsonPath("$.historico[0].status").value("AGENDADO"))
                .andExpect(jsonPath("$.historico[0].pendenteRegistro").value(true));
    }

    private void registrarResultado(String resultado) throws Exception {
        registrar(centro.recepcao(), reserva, resultado).andExpect(status().isOk());
    }

    private ResultActions meus(String status) throws Exception {
        return como(pedro, get("/api/me/agendamentos").param("de", "2026-10-01").param("ate", "2026-10-31")
                .param("status", status)).andExpect(status().isOk());
    }

    private ResultActions encaixar(String inicio) throws Exception {
        return como(centro.recepcao(), post("/api/unidades/{u}/encaixes", centro.unidade().getId())
                .header("Idempotency-Key", UUID.randomUUID().toString()), "{\"listaEsperaId\":" + solicitacao
                + ",\"profissionalId\":" + centro.ana().getId() + ",\"inicio\":\"" + inicio + "\","
                + "\"autorizacaoConfirmada\":true}");
    }

    private String preReserva(String inicio) {
        return "{\"filialId\":" + centro.unidade().getId() + ",\"servicoId\":" + centro.corte().getId()
                + ",\"inicio\":\"" + inicio + "\",\"chaveIdempotencia\":\"" + UUID.randomUUID() + "\"}";
    }

    private ResultActions mcp(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder requisicao)
            throws Exception {
        return mvc.perform(requisicao.header("X-MCP-Service-Key", CHAVE_MCP));
    }
}
