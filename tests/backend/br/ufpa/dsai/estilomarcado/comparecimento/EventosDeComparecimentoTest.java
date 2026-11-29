package br.ufpa.dsai.estilomarcado.comparecimento;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import br.ufpa.dsai.estilomarcado.agendamento.ComparecimentoRegistrado;
import br.ufpa.dsai.estilomarcado.agendamento.ComparecimentoRegistrado.AtendimentoRealizado;
import br.ufpa.dsai.estilomarcado.agendamento.ComparecimentoRegistrado.FaltaRegistrada;
import br.ufpa.dsai.estilomarcado.agendamento.model.AtendimentoStatus;
import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/** Eventos de dominio que a fidelidade e a indicacao vao consumir. */
@RecordApplicationEvents
class EventosDeComparecimentoTest extends CenarioDeComparecimento {

    private static final LocalDateTime DEZ_HORAS = SEGUNDA.atTime(10, 0);

    @Autowired ApplicationEvents publicados;

    private Equipe centro;
    private Usuario joana;
    private long reserva;

    @BeforeEach
    void reservar() throws Exception {
        centro = equipe("Centro");
        joana = cliente("Joana");
        reserva = reserva(joana, centro, centro.ana(), DEZ_HORAS);
        chegarEm(DEZ_HORAS.plusMinutes(35));
        publicados.clear();
    }

    @Test
    void realizadoPublicaAtendimentoRealizadoComAFotografiaDaReserva() throws Exception {
        registrar(centro.contaAna(), reserva, "REALIZADO").andExpect(status().isOk());
        List<ComparecimentoRegistrado> eventos = eventos();
        assertEquals(1, eventos.size());
        AtendimentoRealizado evento = assertInstanceOf(AtendimentoRealizado.class, eventos.getFirst());
        var dados = evento.dados();
        assertEquals(reserva, dados.atendimentoId());
        assertEquals(joana.getId(), dados.clienteUsuarioId());
        assertNotNull(dados.clienteId());
        assertEquals(centro.unidade().getId(), dados.unidadeId());
        assertEquals(centro.ana().getId(), dados.profissionalId());
        assertEquals(centro.corte().getId(), dados.servicoId());
        assertEquals("Corte", dados.servicoNome());
        assertEquals(0, new BigDecimal("50.00").compareTo(dados.precoAcordado()));
        assertEquals(DEZ_HORAS, dados.inicio());
        assertEquals("America/Sao_Paulo", dados.fusoHorario());
        assertEquals(Instant.parse("2026-10-05T13:35:00Z"), dados.registradoEm());
        assertEquals(centro.contaAna().getId(), dados.registradoPorId());
        assertEquals(AtendimentoStatus.AGENDADO, evento.estadoAnterior());
        assertFalse(evento.correcao());
        assertEquals(jdbc.queryForObject("select id from agendamento_evento where atendimento_id=? "
                + "and tipo='COMPARECIMENTO'", Long.class, reserva), evento.eventoId());
    }

    @Test
    void faltaPublicaFaltaRegistrada() throws Exception {
        registrar(centro.recepcao(), reserva, "NAO_COMPARECEU").andExpect(status().isOk());
        List<ComparecimentoRegistrado> eventos = eventos();
        assertEquals(1, eventos.size());
        assertInstanceOf(FaltaRegistrada.class, eventos.getFirst());
        assertEquals(centro.recepcao().getId(), eventos.getFirst().dados().registradoPorId());
    }

    @Test
    void correcaoPublicaONovoResultadoComOAnteriorParaEstorno() throws Exception {
        registrar(centro.recepcao(), reserva, "REALIZADO").andExpect(status().isOk());
        corrigir(centro.admin(), reserva, "NAO_COMPARECEU", "cliente nao veio").andExpect(status().isOk());
        List<ComparecimentoRegistrado> eventos = eventos();
        assertEquals(2, eventos.size());
        FaltaRegistrada estorno = assertInstanceOf(FaltaRegistrada.class, eventos.get(1));
        assertEquals(AtendimentoStatus.REALIZADO, estorno.estadoAnterior());
        assertTrue(estorno.correcao());
        assertNotEquals(eventos.get(0).eventoId(), estorno.eventoId());
        assertEquals(jdbc.queryForObject("select id from agendamento_evento where atendimento_id=? "
                + "and tipo='CORRECAO_REGISTRO'", Long.class, reserva), estorno.eventoId());
    }

    @Test
    void repeticaoERecusaNaoPublicamNada() throws Exception {
        registrar(centro.recepcao(), reserva, "REALIZADO").andExpect(status().isOk());
        publicados.clear();
        registrar(centro.recepcao(), reserva, "REALIZADO").andExpect(status().isOk());
        registrar(centro.recepcao(), reserva, "NAO_COMPARECEU").andExpect(status().isConflict());
        corrigir(centro.recepcao(), reserva, "REALIZADO", "sem mudanca").andExpect(status().isConflict());
        assertEquals(0, eventos().size());
    }

    @Test
    void registroAntesDoInicioNaoPublica() throws Exception {
        RELOGIO.reiniciar();
        registrar(centro.recepcao(), reserva, "REALIZADO").andExpect(status().isConflict());
        assertEquals(0, eventos().size());
    }

    @Test
    void clienteDeBalcaoSemContaPublicaSemUsuario() throws Exception {
        RELOGIO.reiniciar();
        long balcao = id(reservar(centro.recepcao(), centro, centro.bruno(), DEZ_HORAS)
                .andExpect(status().isCreated()).andReturn());
        chegarEm(DEZ_HORAS.plusMinutes(10));
        publicados.clear();
        registrar(centro.recepcao(), balcao, "REALIZADO").andExpect(status().isOk());
        var dados = eventos().getFirst().dados();
        assertNull(dados.clienteUsuarioId());
        assertNotNull(dados.clienteId());
    }

    private List<ComparecimentoRegistrado> eventos() {
        return publicados.stream(ComparecimentoRegistrado.class).toList();
    }
}
