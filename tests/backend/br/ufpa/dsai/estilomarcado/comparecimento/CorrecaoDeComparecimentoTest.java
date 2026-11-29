package br.ufpa.dsai.estilomarcado.comparecimento;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import br.ufpa.dsai.estilomarcado.agendamento.ComparecimentoService;

/** Correcao do registro dentro do prazo, com motivo e auditoria. */
class CorrecaoDeComparecimentoTest extends CenarioDeComparecimento {

    private static final LocalDateTime DEZ_HORAS = SEGUNDA.atTime(10, 0);

    private Equipe centro;
    private long reserva;

    @BeforeEach
    void registrarFalta() throws Exception {
        centro = equipe("Centro");
        reserva = reserva(cliente("Joana"), centro, centro.ana(), DEZ_HORAS);
        chegarEm(DEZ_HORAS.plusMinutes(20));
        registrar(centro.recepcao(), reserva, "NAO_COMPARECEU", "nao chegou").andExpect(status().isOk());
    }

    @Test
    void corrigeFaltaParaRealizadoGuardandoMotivoEEstados() throws Exception {
        chegarEm(DEZ_HORAS.plusHours(3));
        corrigir(centro.admin(), reserva, "REALIZADO", "  chegou atrasada e foi atendida  ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REALIZADO"))
                .andExpect(jsonPath("$.registradoEm").value("2026-10-05T16:00:00Z"))
                .andExpect(jsonPath("$.observacao").value("nao chegou"));
        assertEquals(centro.admin().getId(), jdbc.queryForObject(
                "select registrado_por from atendimento where id=?", Long.class, reserva));
        Map<String, Object> evento = jdbc.queryForMap("select autor_id, estado_anterior, estado_novo, motivo "
                + "from agendamento_evento where atendimento_id=? and tipo='CORRECAO_REGISTRO'", reserva);
        assertEquals(centro.admin().getId(), ((Number) evento.get("autor_id")).longValue());
        assertEquals("NAO_COMPARECEU", evento.get("estado_anterior"));
        assertEquals("REALIZADO", evento.get("estado_novo"));
        assertEquals("chegou atrasada e foi atendida", evento.get("motivo"));
    }

    @Test
    void corrigeDeVoltaEOPrazoRecomecaACadaCorrecao() throws Exception {
        chegarEm(DEZ_HORAS.plusMinutes(20).plusHours(47));
        corrigir(centro.recepcao(), reserva, "REALIZADO", "engano da recepcao").andExpect(status().isOk());
        chegarEm(DEZ_HORAS.plusMinutes(20).plusHours(90));
        corrigir(centro.recepcao(), reserva, "NAO_COMPARECEU", "engano na correcao").andExpect(status().isOk());
        assertEquals("NAO_COMPARECEU", statusGravado(reserva));
        assertEquals(2, eventos(reserva, "CORRECAO_REGISTRO"));
    }

    @Test
    void aceitaNoLimiteExatoDoPrazo() throws Exception {
        chegarEm(DEZ_HORAS.plusMinutes(20).plusHours(48));
        corrigir(centro.recepcao(), reserva, "REALIZADO", "ultimo minuto").andExpect(status().isOk());
    }

    @Test
    void recusaDepoisDoPrazoSemAlterarNada() throws Exception {
        chegarEm(DEZ_HORAS.plusMinutes(20).plusHours(48).plusSeconds(1));
        corrigir(centro.recepcao(), reserva, "REALIZADO", "tarde demais")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("PRAZO_CORRECAO_ENCERRADO"));
        assertEquals("NAO_COMPARECEU", statusGravado(reserva));
        assertEquals(0, eventos(reserva, "CORRECAO_REGISTRO"));
    }

    @Test
    void recusaCorrigirParaOMesmoResultado() throws Exception {
        corrigir(centro.recepcao(), reserva, "NAO_COMPARECEU", "confirmando a falta")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("COMPARECIMENTO_SEM_MUDANCA"));
    }

    @Test
    void recusaCorrigirAtendimentoSemRegistro() throws Exception {
        long outra = reservaFuturaQueJaComecou();
        corrigir(centro.recepcao(), outra, "REALIZADO", "sem registro antes")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("COMPARECIMENTO_NAO_REGISTRADO"));
        assertEquals("AGENDADO", statusGravado(outra));
    }

    @ParameterizedTest
    @CsvSource(value = {"NULO", "''", "'   '", "ok", "' ok '"}, nullValues = "NULO")
    void exigeMotivoDeTresAQuinhentosCaracteres(String motivo) throws Exception {
        corrigir(centro.recepcao(), reserva, "REALIZADO", motivo).andExpect(status().isBadRequest());
        assertEquals("NAO_COMPARECEU", statusGravado(reserva));
    }

    @Test
    void recusaMotivoLongoEAceitaOLimite() throws Exception {
        corrigir(centro.recepcao(), reserva, "REALIZADO", "m".repeat(501)).andExpect(status().isBadRequest());
        corrigir(centro.recepcao(), reserva, "REALIZADO", "m".repeat(500)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource({"AGENDADO", "CANCELADO"})
    void recusaCorrigirParaStatusQueNaoEResultado(String resultado) throws Exception {
        corrigir(centro.recepcao(), reserva, resultado, "motivo valido").andExpect(status().isBadRequest());
        assertEquals("NAO_COMPARECEU", statusGravado(reserva));
    }

    @Test
    void correcaoNaoMexeNaOcupacaoDaAgenda() throws Exception {
        corrigir(centro.recepcao(), reserva, "REALIZADO", "foi atendida").andExpect(status().isOk());
        assertEquals(Boolean.TRUE, jdbc.queryForObject("select ativa from agenda_ocupacao "
                + "where origem_tipo='ATENDIMENTO' and origem_id=?", Boolean.class, reserva));
    }

    @Test
    void prazoPrecisaSerPositivo() {
        for (Duration prazo : new Duration[] {null, Duration.ZERO, Duration.ofHours(-1)}) {
            assertThrows(IllegalStateException.class,
                    () -> new ComparecimentoService(null, null, null, null, null, null, null, null, prazo));
        }
    }

    /** Volta o relogio, reserva com Bruno as 10:00 e chega ao atendimento sem registrar nada. */
    private long reservaFuturaQueJaComecou() throws Exception {
        RELOGIO.reiniciar();
        long id = reserva(cliente("Pedro"), centro, centro.bruno(), DEZ_HORAS);
        chegarEm(DEZ_HORAS.plusMinutes(20));
        return id;
    }
}
