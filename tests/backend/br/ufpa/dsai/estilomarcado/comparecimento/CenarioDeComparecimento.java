package br.ufpa.dsai.estilomarcado.comparecimento;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.*;

import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.catalogo.model.Profissional;
import br.ufpa.dsai.estilomarcado.regressao.CenarioDeAgenda;

/**
 * Base dos testes de comparecimento: reserva pela API enquanto o horario e
 * futuro e depois avanca o relogio ate o atendimento, como acontece no salao.
 */
abstract class CenarioDeComparecimento extends CenarioDeAgenda {

    static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");
    static final LocalDateTime DEZ_HORAS = SEGUNDA.atTime(10, 0);

    /** Preenchidos por {@link #reservaDaJoanaAsDez()}. */
    Equipe centro;
    Usuario joana;
    long reserva;

    /** Cenario mais comum: no Centro, Joana reservou com a Ana as 10:00 de segunda. */
    void reservaDaJoanaAsDez() throws Exception {
        centro = equipe("Centro");
        joana = cliente("Joana");
        reserva = reserva(joana, centro, centro.ana(), DEZ_HORAS);
    }

    /** Leva o relogio ao horario local de Sao Paulo informado. */
    void chegarEm(LocalDateTime local) {
        RELOGIO.irPara(local.atZone(SAO_PAULO).toInstant());
    }

    /** Reserva pela cliente informada e devolve o id do atendimento criado. */
    long reserva(Usuario cliente, Equipe equipe, Profissional profissional, LocalDateTime inicio) throws Exception {
        return id(reservar(cliente, equipe, profissional, inicio).andExpect(status().isCreated()).andReturn());
    }

    ResultActions registrar(Usuario quem, long atendimento, String resultado, String observacao) throws Exception {
        return como(quem, post("/api/agendamentos/{id}/comparecimento", atendimento), corpo(resultado, "observacao", observacao));
    }

    ResultActions registrar(Usuario quem, long atendimento, String resultado) throws Exception {
        return registrar(quem, atendimento, resultado, null);
    }

    ResultActions corrigir(Usuario quem, long atendimento, String resultado, String motivo) throws Exception {
        return como(quem, patch("/api/agendamentos/{id}/comparecimento", atendimento), corpo(resultado, "motivo", motivo));
    }

    String statusGravado(long atendimento) {
        return jdbc.queryForObject("select status from atendimento where id=?", String.class, atendimento);
    }

    int eventos(long atendimento, String tipo) {
        return contar("select count(*) from agendamento_evento where atendimento_id=? and tipo=?", atendimento, tipo);
    }

    static String corpo(String resultado, String campoTexto, String texto) {
        String valor = resultado == null ? "null" : "\"" + resultado + "\"";
        String extra = texto == null ? "" : ",\"" + campoTexto + "\":\"" + texto + "\"";
        return "{\"resultado\":" + valor + extra + "}";
    }
}
