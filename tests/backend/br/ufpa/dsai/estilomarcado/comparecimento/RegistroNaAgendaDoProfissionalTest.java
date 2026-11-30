package br.ufpa.dsai.estilomarcado.comparecimento;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Instant;

import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.ResultActions;

/**
 * O que a tela precisa para oferecer Compareceu, Faltou e Corrigir: a agenda
 * do profissional e as respostas de agendamento trazem quando o resultado foi
 * registrado, a observacao e ate quando a correcao vale (48 horas).
 */
class RegistroNaAgendaDoProfissionalTest extends CenarioDeComparecimento {

    /** 10:20 de segunda em Sao Paulo = 13:20 UTC. */
    private static final Instant DEZ_E_VINTE_UTC = Instant.parse("2026-10-05T13:20:00Z");

    @BeforeEach
    void atendimentoDaJoana() throws Exception {
        reservaDaJoanaAsDez();
        chegarEm(DEZ_HORAS.plusMinutes(20));
    }

    @Test
    void semRegistroAAgendaMostraSoQueEstaPendente() throws Exception {
        agendaDaAna().andExpect(jsonPath("$[0].id").value(reserva))
                .andExpect(jsonPath("$[0].pendenteRegistro").value(true))
                .andExpect(jsonPath("$[0].registradoEm").doesNotExist())
                .andExpect(jsonPath("$[0].observacao").doesNotExist())
                .andExpect(jsonPath("$[0].corrigivelAte").doesNotExist());
    }

    @Test
    void registroDevolveAteQuandoPodeSerCorrigido() throws Exception {
        registrar(centro.contaAna(), reserva, "REALIZADO", "chegou no horario")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registradoEm").value("2026-10-05T13:20:00Z"))
                .andExpect(jsonPath("$.corrigivelAte").value("2026-10-07T13:20:00Z"));
    }

    @Test
    void agendaTrazORegistroEOPrazo() throws Exception {
        registrar(centro.recepcao(), reserva, "NAO_COMPARECEU", "nao avisou").andExpect(status().isOk());
        agendaDaAna().andExpect(jsonPath("$[0].status").value("NAO_COMPARECEU"))
                .andExpect(jsonPath("$[0].pendenteRegistro").value(false))
                .andExpect(jsonPath("$[0].registradoEm").value(DEZ_E_VINTE_UTC.toString()))
                .andExpect(jsonPath("$[0].observacao").value("nao avisou"))
                .andExpect(jsonPath("$[0].corrigivelAte").value("2026-10-07T13:20:00Z"));
    }

    @Test
    void correcaoEmpurraOPrazo() throws Exception {
        registrar(centro.recepcao(), reserva, "NAO_COMPARECEU").andExpect(status().isOk());
        chegarEm(DEZ_HORAS.plusHours(30));
        corrigir(centro.contaAna(), reserva, "REALIZADO", "estava na sala de espera")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.corrigivelAte").value("2026-10-08T19:00:00Z"));
        agendaDaAna().andExpect(jsonPath("$[0].corrigivelAte").value("2026-10-08T19:00:00Z"));
    }

    @Test
    void depoisDoPrazoACorrecaoERecusadaComOMesmoLimite() throws Exception {
        registrar(centro.recepcao(), reserva, "REALIZADO").andExpect(status().isOk());
        RELOGIO.irPara(Instant.parse("2026-10-07T13:20:00.001Z"));
        corrigir(centro.recepcao(), reserva, "NAO_COMPARECEU", "registro errado")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("PRAZO_CORRECAO_ENCERRADO"));
    }

    @Test
    void noUltimoInstanteDoPrazoACorrecaoAindaVale() throws Exception {
        registrar(centro.recepcao(), reserva, "REALIZADO").andExpect(status().isOk());
        RELOGIO.irPara(Instant.parse("2026-10-07T13:20:00Z"));
        corrigir(centro.recepcao(), reserva, "NAO_COMPARECEU", "registro errado").andExpect(status().isOk());
    }

    @Test
    void detalheDoAgendamentoTambemTrazOPrazo() throws Exception {
        registrar(centro.recepcao(), reserva, "REALIZADO").andExpect(status().isOk());
        como(centro.recepcao(), get("/api/agendamentos/{id}", reserva))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.corrigivelAte").value("2026-10-07T13:20:00Z"));
    }

    private ResultActions agendaDaAna() throws Exception {
        return como(centro.contaAna(), get("/api/painel/agenda").param("data", SEGUNDA.toString()))
                .andExpect(status().isOk());
    }
}
