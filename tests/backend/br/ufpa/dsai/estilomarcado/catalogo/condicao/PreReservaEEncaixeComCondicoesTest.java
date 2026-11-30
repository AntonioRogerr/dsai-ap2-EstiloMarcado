package br.ufpa.dsai.estilomarcado.catalogo.condicao;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;

/**
 * Pre-reserva do MCP e encaixe da lista de espera com a duracao propria do
 * profissional, com PostgreSQL real.
 */
class PreReservaEEncaixeComCondicoesTest extends CenarioDeCondicoes {

    /** Barba so com o Bruno, que leva 60 min e cobra R$ 70,00 nela. */
    Servico barba;

    @BeforeEach
    void barbaDoBruno() {
        barba = servico(centro.unidade(), "Barba", 20, 0, centro.bruno());
        jdbc.update("insert into condicao_profissional_servico(servico_id, profissional_id, preco, duracao_minutos)"
                + " values (?, ?, 70, 60)", barba.getId(), centro.bruno().getId());
    }

    @Test
    void preReservaDoMcpSeguraOTempoDoProfissional() throws Exception {
        preReservar(SEGUNDA.atTime(9, 0)).andExpect(status().isOk())
                .andExpect(jsonPath("$.profissionalId").value(centro.bruno().getId()));

        assertEquals(60, jdbc.queryForObject("select duracao_minutos from pre_reserva where profissional_id = ?",
                Integer.class, centro.bruno().getId()));
        assertFalse(inicios(centro, barba, SEGUNDA, centro.bruno()).contains("2026-10-05T09:30:00"));
        reservar(cliente("Pedro"), centro, centro.corte(), centro.bruno(), SEGUNDA.atTime(9, 45), UUID.randomUUID())
                .andExpect(status().isConflict());
    }

    @Test
    void preReservaConfirmadaViraReservaComAsCondicoesDoProfissional() throws Exception {
        String token = token(preReservar(SEGUNDA.atTime(9, 0)));

        Usuario joana = cliente("Joana");
        confirmar(joana, token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.precoAcordado").value(70.0))
                .andExpect(jsonPath("$.fim").value("2026-10-05T10:00:00"));
    }

    @Test
    void condicaoDoProfissionalAlteradaDepoisDaPreReservaImpedeAConfirmacao() throws Exception {
        String token = token(preReservar(SEGUNDA.atTime(9, 0)));
        jdbc.update("update condicao_profissional_servico set duracao_minutos = 90 where servico_id = ?",
                barba.getId());

        confirmar(cliente("Joana"), token)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("PRE_RESERVA_ALTERADA"));
        assertEquals(0, contar("select count(*) from atendimento"));
    }

    @Test
    void precoDoProfissionalAlteradoNaoImpedeAConfirmacaoMasValeOAtual() throws Exception {
        String token = token(preReservar(SEGUNDA.atTime(9, 0)));
        jdbc.update("update condicao_profissional_servico set preco = 75 where servico_id = ?", barba.getId());

        confirmar(cliente("Joana"), token).andExpect(status().isOk()).andExpect(jsonPath("$.precoAcordado").value(75.0));
    }

    @Test
    void encaixeDaListaDeEsperaConfereAFaixaComADuracaoDoProfissional() throws Exception {
        Usuario joana = cliente("Joana");
        long solicitacao = id(como(joana, post("/api/unidades/{u}/lista-espera", centro.unidade().getId()),
                "{\"servicoId\":" + centro.corte().getId() + ",\"dataInicio\":\"" + SEGUNDA + "\",\"dataFim\":\""
                        + SEGUNDA + "\",\"horaInicio\":\"09:00\",\"horaFim\":\"10:00\"}")
                .andExpect(status().isCreated()).andReturn());
        condicao(centro.bruno(), BigDecimal.TEN, 90, null);

        encaixar(solicitacao, centro.bruno().getId(), SEGUNDA.atTime(9, 0))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("PREFERENCIA_INCOMPATIVEL"));
        encaixar(solicitacao, centro.ana().getId(), SEGUNDA.atTime(9, 30)).andExpect(status().isCreated());
    }

    private ResultActions preReservar(LocalDateTime inicio) throws Exception {
        return mvc.perform(post("/api/mcp/internal/agendamentos").header("X-MCP-Service-Key", CHAVE_MCP)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"filialId\":" + centro.unidade().getId() + ",\"servicoId\":" + barba.getId()
                        + ",\"inicio\":\"" + inicio + "\",\"chaveIdempotencia\":\"" + UUID.randomUUID() + "\"}"));
    }

    private ResultActions confirmar(Usuario cliente, String token) throws Exception {
        return como(cliente, post("/api/checkout/pre-reservas/confirmacoes"), "{\"token\":\"" + token + "\"}");
    }

    private ResultActions encaixar(long solicitacao, long profissional, LocalDateTime inicio) throws Exception {
        return como(centro.recepcao(), post("/api/unidades/{u}/encaixes", centro.unidade().getId())
                .header("Idempotency-Key", UUID.randomUUID().toString()), "{\"listaEsperaId\":" + solicitacao
                + ",\"profissionalId\":" + profissional + ",\"inicio\":\"" + inicio
                + "\",\"autorizacaoConfirmada\":true}");
    }

    /** O token vai no fragmento do link de checkout ({@code #t=...}). */
    private static String token(ResultActions preReserva) throws Exception {
        String link = campo(preReserva.andExpect(status().isOk()).andReturn(), "$.checkoutUrl");
        return link.substring(link.indexOf("#t=") + 3);
    }
}
