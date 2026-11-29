package br.ufpa.dsai.estilomarcado.comparecimento;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/** Transicoes do primeiro registro de comparecimento pela API. */
class RegistroDeComparecimentoTest extends CenarioDeComparecimento {

    private static final LocalDateTime DEZ_HORAS = SEGUNDA.atTime(10, 0);

    private Equipe centro;
    private Usuario joana;
    private long reserva;

    @BeforeEach
    void reservar() throws Exception {
        centro = equipe("Centro");
        joana = cliente("Joana");
        reserva = reserva(joana, centro, centro.ana(), DEZ_HORAS);
    }

    @ParameterizedTest
    @CsvSource({"REALIZADO, COMPARECIMENTO", "NAO_COMPARECEU, FALTA"})
    void registraOResultadoDepoisDoInicio(String resultado, String tipoDoEvento) throws Exception {
        chegarEm(DEZ_HORAS.plusMinutes(40));
        registrar(centro.recepcao(), reserva, resultado, "  anotado na recepcao  ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(resultado))
                .andExpect(jsonPath("$.registradoEm").value("2026-10-05T13:40:00Z"))
                .andExpect(jsonPath("$.observacao").value("anotado na recepcao"))
                .andExpect(jsonPath("$.pendenteRegistro").value(false));
        assertEquals(resultado, statusGravado(reserva));
        assertEquals(centro.recepcao().getId(), jdbc.queryForObject(
                "select registrado_por from atendimento where id=?", Long.class, reserva));
        assertEquals(1, eventos(reserva, tipoDoEvento));
        assertEquals("AGENDADO", jdbc.queryForObject("select estado_anterior from agendamento_evento "
                + "where atendimento_id=? and tipo=?", String.class, reserva, tipoDoEvento));
        assertEquals(resultado, jdbc.queryForObject("select estado_novo from agendamento_evento "
                + "where atendimento_id=? and tipo=?", String.class, reserva, tipoDoEvento));
    }

    @Test
    void registraNoInstanteExatoDoInicio() throws Exception {
        chegarEm(DEZ_HORAS);
        registrar(centro.admin(), reserva, "REALIZADO").andExpect(status().isOk());
        assertEquals("REALIZADO", statusGravado(reserva));
    }

    @Test
    void recusaAntesDoInicioSemGravarNada() throws Exception {
        chegarEm(DEZ_HORAS.minusMinutes(1));
        registrar(centro.recepcao(), reserva, "NAO_COMPARECEU")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AGENDAMENTO_NAO_INICIADO"));
        assertEquals("AGENDADO", statusGravado(reserva));
        assertEquals(0, eventos(reserva, "FALTA"));
    }

    @Test
    void registraAtendimentoConfirmadoGuardandoOEstadoAnterior() throws Exception {
        como(centro.recepcao(), post("/api/agendamentos/{id}/confirmacoes", reserva)).andExpect(status().isOk());
        chegarEm(DEZ_HORAS.plusMinutes(5));
        registrar(centro.recepcao(), reserva, "REALIZADO").andExpect(status().isOk());
        assertEquals("CONFIRMADO", jdbc.queryForObject("select estado_anterior from agendamento_evento "
                + "where atendimento_id=? and tipo='COMPARECIMENTO'", String.class, reserva));
    }

    @Test
    void recusaAtendimentoCancelado() throws Exception {
        como(joana, post("/api/agendamentos/{id}/cancelamentos", reserva)).andExpect(status().isOk());
        chegarEm(DEZ_HORAS.plusMinutes(5));
        registrar(centro.recepcao(), reserva, "REALIZADO")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AGENDAMENTO_CANCELADO"));
        assertEquals("CANCELADO", statusGravado(reserva));
    }

    @Test
    void repetirOMesmoResultadoNaoGravaOutroEvento() throws Exception {
        chegarEm(DEZ_HORAS.plusMinutes(30));
        registrar(centro.recepcao(), reserva, "REALIZADO", "primeiro").andExpect(status().isOk());
        chegarEm(DEZ_HORAS.plusMinutes(50));
        registrar(centro.admin(), reserva, "REALIZADO", "segundo")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registradoEm").value("2026-10-05T13:30:00Z"))
                .andExpect(jsonPath("$.observacao").value("primeiro"));
        assertEquals(1, eventos(reserva, "COMPARECIMENTO"));
        assertEquals(centro.recepcao().getId(), jdbc.queryForObject(
                "select registrado_por from atendimento where id=?", Long.class, reserva));
    }

    @Test
    void pedirOutroResultadoDepoisDoRegistroExigeCorrecao() throws Exception {
        chegarEm(DEZ_HORAS.plusMinutes(30));
        registrar(centro.recepcao(), reserva, "NAO_COMPARECEU").andExpect(status().isOk());
        registrar(centro.recepcao(), reserva, "REALIZADO")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("COMPARECIMENTO_JA_REGISTRADO"));
        assertEquals("NAO_COMPARECEU", statusGravado(reserva));
    }

    @ParameterizedTest
    @CsvSource({"AGENDADO", "CONFIRMADO", "CANCELADO", "FALTOU"})
    void recusaResultadoQueNaoEDeComparecimento(String resultado) throws Exception {
        chegarEm(DEZ_HORAS.plusMinutes(30));
        registrar(centro.recepcao(), reserva, resultado).andExpect(status().isBadRequest());
        assertEquals("AGENDADO", statusGravado(reserva));
    }

    @Test
    void recusaPedidoSemResultadoEObservacaoLonga() throws Exception {
        chegarEm(DEZ_HORAS.plusMinutes(30));
        registrar(centro.recepcao(), reserva, null).andExpect(status().isBadRequest());
        registrar(centro.recepcao(), reserva, "REALIZADO", "x".repeat(501)).andExpect(status().isBadRequest());
        registrar(centro.recepcao(), reserva, "REALIZADO", "x".repeat(500)).andExpect(status().isOk());
    }

    @Test
    void observacaoEmBrancoFicaVazia() throws Exception {
        chegarEm(DEZ_HORAS.plusMinutes(30));
        registrar(centro.recepcao(), reserva, "REALIZADO", "   ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.observacao").doesNotExist());
    }

    @Test
    void atendimentoInexistenteResponde404() throws Exception {
        registrar(centro.recepcao(), reserva + 1000, "REALIZADO").andExpect(status().isNotFound());
    }

    @Test
    void depoisDoRegistroNaoDaParaConfirmarCancelarNemReagendar() throws Exception {
        chegarEm(DEZ_HORAS.plusMinutes(30));
        registrar(centro.recepcao(), reserva, "REALIZADO").andExpect(status().isOk());
        como(centro.recepcao(), post("/api/agendamentos/{id}/confirmacoes", reserva))
                .andExpect(status().isConflict());
        como(centro.recepcao(), post("/api/agendamentos/{id}/cancelamentos", reserva))
                .andExpect(status().isConflict());
        assertEquals("REALIZADO", statusGravado(reserva));
    }

    @Test
    void registroNaoAlteraAsCondicoesAcordadas() throws Exception {
        jdbc.update("update servico set preco=99, duracao_minutos=60, nome='Corte premium' where id=?",
                centro.corte().getId());
        chegarEm(DEZ_HORAS.plusMinutes(30));
        registrar(centro.recepcao(), reserva, "REALIZADO")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.servicoNome").value("Corte"))
                .andExpect(jsonPath("$.precoAcordado").value(50.0))
                .andExpect(jsonPath("$.fim").value("2026-10-05T10:30:00"));
    }

    @Test
    void registroNaoNotificaOCliente() throws Exception {
        int antes = contar("select count(*) from notificacao_interna where usuario_id=?", joana.getId());
        chegarEm(DEZ_HORAS.plusMinutes(30));
        registrar(centro.recepcao(), reserva, "NAO_COMPARECEU").andExpect(status().isOk());
        assertEquals(antes, contar("select count(*) from notificacao_interna where usuario_id=?", joana.getId()));
    }
}
