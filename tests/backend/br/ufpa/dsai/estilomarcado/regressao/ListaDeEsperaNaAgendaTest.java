package br.ufpa.dsai.estilomarcado.regressao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * A lista de espera e o encaixe da recepcao passam pelo mesmo motor da
 * agenda: so oferecem e so confirmam um horario que a agenda libera, dentro
 * da preferencia do cliente e do horizonte de 60 dias.
 */
class ListaDeEsperaNaAgendaTest extends CenarioDeAgenda {

    private Equipe centro;
    private Usuario joana;
    private long reservaDoPedro;
    private long solicitacao;

    @BeforeEach
    void manhaLotada() throws Exception {
        centro = equipe("Centro");
        joana = cliente("Joana");
        reservaDoPedro = id(reservar(cliente("Pedro"), centro, centro.ana(), SEGUNDA.atTime(10, 0))
                .andExpect(status().isCreated()).andReturn());
        reservar(cliente("Rita"), centro, centro.ana(), SEGUNDA.atTime(10, 30)).andExpect(status().isCreated());
        solicitacao = id(entrar("{\"servicoId\":" + centro.corte().getId() + ",\"profissionalId\":"
                + centro.ana().getId() + ",\"dataInicio\":\"" + SEGUNDA + "\",\"dataFim\":\"" + SEGUNDA
                + "\",\"horaInicio\":\"10:00\",\"horaFim\":\"11:00\"}").andExpect(status().isCreated()).andReturn());
    }

    @ParameterizedTest(name = "preferencia {0} e recusada com {1}")
    @CsvSource(delimiter = ';', value = {
            "\"dataInicio\":\"2026-09-30\",\"dataFim\":\"2026-10-05\"; 400",
            "\"dataInicio\":\"2026-11-25\",\"dataFim\":\"2026-12-01\"; 400",
            "\"dataInicio\":\"2026-10-02\",\"dataFim\":\"2026-11-02\"; 400",
            "\"dataInicio\":\"2026-10-05\",\"dataFim\":\"2026-10-05\",\"horaInicio\":\"10:00\"; 400",
            "\"dataInicio\":\"2026-10-05\",\"dataFim\":\"2026-10-05\",\"horaInicio\":\"11:00\",\"horaFim\":\"10:00\"; 400"
    })
    void preferenciaSegueOHorizonteDaAgenda(String datas, int esperado) throws Exception {
        entrar("{\"servicoId\":" + centro.corte().getId() + "," + datas + "}").andExpect(status().is(esperado));
    }

    @Test
    void profissionalDaPreferenciaPrecisaEstarHabilitado() throws Exception {
        var barba = servico(centro.unidade(), "Barba", 20, 0, centro.bruno());
        entrar("{\"servicoId\":" + barba.getId() + ",\"profissionalId\":" + centro.ana().getId()
                + ",\"dataInicio\":\"" + SEGUNDA + "\",\"dataFim\":\"" + SEGUNDA + "\"}").andExpect(status().isNotFound());
    }

    @Test
    void aceitarAOfertaReservaEEncerraASolicitacao() throws Exception {
        como(centro.recepcao(), post("/api/agendamentos/{id}/cancelamentos", reservaDoPedro)).andExpect(status().isOk());
        long oferta = ofertar(SEGUNDA.atTime(10, 0));
        long atendimento = id(aceitar(oferta).andExpect(status().isCreated())
                .andExpect(jsonPath("$.inicio").value("2026-10-05T10:00:00")).andReturn());
        assertEquals("ATENDIDA", jdbc.queryForObject("select status from lista_espera where id=?", String.class,
                solicitacao));
        assertEquals(solicitacao, jdbc.queryForObject("select lista_espera_id from atendimento where id=?",
                Long.class, atendimento));
        assertEquals(2, contar("select count(*) from agenda_ocupacao where ativa"));
    }

    @Test
    void ofertaCujoHorarioFoiTomadoNaoReservaDeNovo() throws Exception {
        como(centro.recepcao(), post("/api/agendamentos/{id}/cancelamentos", reservaDoPedro)).andExpect(status().isOk());
        long oferta = ofertar(SEGUNDA.atTime(10, 0));
        reservar(cliente("Lia"), centro, centro.ana(), SEGUNDA.atTime(10, 0)).andExpect(status().isCreated());

        aceitar(oferta).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("HORARIO_INDISPONIVEL"));
        assertEquals("INDISPONIVEL", jdbc.queryForObject("select status from lista_espera_oferta where id=?",
                String.class, oferta));
        assertEquals("ATIVA", jdbc.queryForObject("select status from lista_espera where id=?", String.class,
                solicitacao));
        assertEquals(2, contar("select count(*) from agenda_ocupacao where ativa"));
    }

    @Test
    void ofertaAtingidaPorBloqueioNovoTambemERecusada() throws Exception {
        como(centro.recepcao(), post("/api/agendamentos/{id}/cancelamentos", reservaDoPedro)).andExpect(status().isOk());
        long oferta = ofertar(SEGUNDA.atTime(10, 0));
        como(centro.admin(), post("/api/unidades/{u}/bloqueios", centro.unidade().getId()),
                "{\"data\":\"" + SEGUNDA + "\",\"diaInteiro\":false,\"horaInicio\":\"10:00\",\"horaFim\":\"10:30\"}")
                .andExpect(status().isCreated());
        aceitar(oferta).andExpect(status().isConflict());
        assertEquals(0, contar("select count(*) from atendimento where lista_espera_id is not null"));
    }

    @ParameterizedTest(name = "encaixe as {0} com {1}: {2}")
    @CsvSource({
            "10:00, ana, 409", "11:30, ana, 409", "10:00, bruno, 409", "10:15, ana, 409"
    })
    void encaixeSoNoHorarioLivreEDentroDaPreferencia(String hora, String profissional, int esperado)
            throws Exception {
        encaixar(hora, "ana".equals(profissional) ? centro.ana().getId() : centro.bruno().getId(), true)
                .andExpect(status().is(esperado));
        assertEquals(2, contar("select count(*) from atendimento where status<>'CANCELADO'"));
    }

    @Test
    void encaixeValidoDepoisDoCancelamentoExigeAutorizacaoDoCliente() throws Exception {
        como(centro.recepcao(), post("/api/agendamentos/{id}/cancelamentos", reservaDoPedro)).andExpect(status().isOk());
        encaixar("10:00", centro.ana().getId(), false).andExpect(status().isBadRequest());
        encaixar("10:00", centro.ana().getId(), true).andExpect(status().isCreated());
        assertEquals("ATENDIDA", jdbc.queryForObject("select status from lista_espera where id=?", String.class,
                solicitacao));
        Equipe norte = equipe("Norte");
        como(norte.recepcao(), post("/api/unidades/{u}/encaixes", norte.unidade().getId())
                .header("Idempotency-Key", UUID.randomUUID().toString()), "{\"listaEsperaId\":" + solicitacao
                + ",\"profissionalId\":" + centro.ana().getId() + ",\"inicio\":\"2026-10-05T10:00:00\","
                + "\"autorizacaoConfirmada\":true}").andExpect(status().isNotFound());
    }

    private ResultActions entrar(String preferencias) throws Exception {
        return como(joana, post("/api/unidades/{u}/lista-espera", centro.unidade().getId()), preferencias);
    }

    private ResultActions aceitar(long oferta) throws Exception {
        return como(joana, post("/api/me/lista-espera/{id}/ofertas/{oferta}/aceitacoes", solicitacao, oferta)
                .header("Idempotency-Key", UUID.randomUUID().toString()));
    }

    private ResultActions encaixar(String hora, Long profissionalId, boolean autorizado) throws Exception {
        return como(centro.recepcao(), post("/api/unidades/{u}/encaixes", centro.unidade().getId())
                .header("Idempotency-Key", UUID.randomUUID().toString()), "{\"listaEsperaId\":" + solicitacao
                + ",\"profissionalId\":" + profissionalId + ",\"inicio\":\"2026-10-05T" + hora + ":00\","
                + "\"autorizacaoConfirmada\":" + autorizado + "}");
    }

    /**
     * Registra a oferta como o agendador da lista de espera faria. O agendador
     * expira solicitacoes pelo relogio do banco, e nao pelo relogio fixo dos
     * testes, por isso a oferta e criada direto na tabela.
     */
    private long ofertar(LocalDateTime inicio) {
        return jdbc.queryForObject("""
                insert into lista_espera_oferta(lista_espera_id,profissional_id,inicio,fuso_horario,expira_em)
                values (?,?,?,?,?) returning id
                """, Long.class, solicitacao, centro.ana().getId(), inicio, "America/Sao_Paulo",
                java.sql.Timestamp.from(AGORA.plusSeconds(900)));
    }
}
