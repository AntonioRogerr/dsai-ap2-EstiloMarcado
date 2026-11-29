package br.ufpa.dsai.estilomarcado.comparecimento;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/** Auditoria do comparecimento: quem registrou, quando, o que mudou e por que. */
class HistoricoDeComparecimentoTest extends CenarioDeComparecimento {

    private static final LocalDateTime DEZ_HORAS = SEGUNDA.atTime(10, 0);

    private Equipe centro;
    private long reserva;

    @BeforeEach
    void reservar() throws Exception {
        centro = equipe("Centro");
        reserva = reserva(cliente("Joana"), centro, centro.ana(), DEZ_HORAS);
        como(centro.recepcao(), post("/api/agendamentos/{id}/confirmacoes", reserva)).andExpect(status().isOk());
    }

    @Test
    void semRegistroOHistoricoEVazioMesmoComOutrosEventosDaReserva() throws Exception {
        historico(centro.recepcao()).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        assertEquals(2, contar("select count(*) from agendamento_evento where atendimento_id=?", reserva));
    }

    @Test
    void mostraRegistroECorrecoesEmOrdemComAutorEMotivo() throws Exception {
        chegarEm(DEZ_HORAS.plusMinutes(20));
        registrar(centro.recepcao(), reserva, "NAO_COMPARECEU", "nao chegou").andExpect(status().isOk());
        chegarEm(DEZ_HORAS.plusHours(2));
        corrigir(centro.admin(), reserva, "REALIZADO", "chegou atrasada").andExpect(status().isOk());
        historico(centro.contaAna())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].tipo").value("FALTA"))
                .andExpect(jsonPath("$[0].autorId").value(centro.recepcao().getId()))
                .andExpect(jsonPath("$[0].autorNome").value(centro.recepcao().getNome()))
                .andExpect(jsonPath("$[0].ocorridoEm").value("2026-10-05T13:20:00Z"))
                .andExpect(jsonPath("$[0].estadoAnterior").value("CONFIRMADO"))
                .andExpect(jsonPath("$[0].estadoNovo").value("NAO_COMPARECEU"))
                .andExpect(jsonPath("$[0].motivo").doesNotExist())
                .andExpect(jsonPath("$[1].tipo").value("CORRECAO_REGISTRO"))
                .andExpect(jsonPath("$[1].autorId").value(centro.admin().getId()))
                .andExpect(jsonPath("$[1].ocorridoEm").value("2026-10-05T15:00:00Z"))
                .andExpect(jsonPath("$[1].estadoAnterior").value("NAO_COMPARECEU"))
                .andExpect(jsonPath("$[1].estadoNovo").value("REALIZADO"))
                .andExpect(jsonPath("$[1].motivo").value("chegou atrasada"));
    }

    @Test
    void registroRepetidoNaoApareceDuasVezes() throws Exception {
        chegarEm(DEZ_HORAS.plusMinutes(20));
        registrar(centro.recepcao(), reserva, "REALIZADO").andExpect(status().isOk());
        registrar(centro.admin(), reserva, "REALIZADO").andExpect(status().isOk());
        historico(centro.admin()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].tipo").value("COMPARECIMENTO"));
    }

    @Test
    void atendimentoInexistenteResponde404() throws Exception {
        como(centro.recepcao(), get("/api/agendamentos/{id}/comparecimento/historico", reserva + 1000))
                .andExpect(status().isNotFound());
    }

    private ResultActions historico(Usuario quem) throws Exception {
        return como(quem, get("/api/agendamentos/{id}/comparecimento/historico", reserva));
    }
}
