package br.ufpa.dsai.estilomarcado.comparecimento;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.agendamento.model.Atendimento;
import br.ufpa.dsai.estilomarcado.agendamento.model.AtendimentoStatus;
import br.ufpa.dsai.estilomarcado.agendamento.model.Cliente;
import br.ufpa.dsai.estilomarcado.autenticacao.model.EstadoConta;
import br.ufpa.dsai.estilomarcado.autenticacao.model.PerfilUsuario;
import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.catalogo.model.Profissional;
import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;
import br.ufpa.dsai.estilomarcado.catalogo.model.Unidade;

/** Regras do comparecimento que vivem no enum e na entidade, sem banco. */
class AtendimentoComparecimentoTest {

    /** Segunda, 05/10/2026, 10:00 em Sao Paulo = 13:00 UTC. */
    private static final LocalDateTime DEZ_HORAS = LocalDateTime.parse("2026-10-05T10:00:00");
    private static final Instant INICIO_UTC = Instant.parse("2026-10-05T13:00:00Z");

    @ParameterizedTest
    @CsvSource({
            "AGENDADO, true, false",
            "CONFIRMADO, true, false",
            "CANCELADO, false, false",
            "REALIZADO, false, true",
            "NAO_COMPARECEU, false, true"})
    void classificaCadaStatus(AtendimentoStatus status, boolean emAberto, boolean registrado) {
        assertEquals(emAberto, status.emAberto());
        assertEquals(registrado, status.registrado());
    }

    @Test
    void inicioNoTempoUsaOFusoGravadoNaReserva() {
        assertEquals(INICIO_UTC, atendimento(AtendimentoStatus.AGENDADO).inicioNoTempo());
    }

    @Test
    void pendenteDeRegistroSoQuandoEmAbertoEDepoisDoInicio() {
        Atendimento agendado = atendimento(AtendimentoStatus.AGENDADO);
        assertFalse(agendado.pendenteDeRegistro(INICIO_UTC.minusSeconds(1)));
        assertTrue(agendado.pendenteDeRegistro(INICIO_UTC));
        assertTrue(agendado.pendenteDeRegistro(INICIO_UTC.plusSeconds(86_400)));
        assertTrue(atendimento(AtendimentoStatus.CONFIRMADO).pendenteDeRegistro(INICIO_UTC));
        assertFalse(atendimento(AtendimentoStatus.CANCELADO).pendenteDeRegistro(INICIO_UTC));
        Atendimento realizado = atendimento(AtendimentoStatus.AGENDADO);
        realizado.registrarComparecimento(AtendimentoStatus.REALIZADO, autor(), INICIO_UTC, null);
        assertFalse(realizado.pendenteDeRegistro(INICIO_UTC.plusSeconds(60)));
    }

    @Test
    void registroGravaResultadoAutorEInstanteSemTocarNasCondicoesAcordadas() {
        Atendimento atendimento = atendimento(AtendimentoStatus.CONFIRMADO);
        Usuario autor = autor();
        Instant quando = INICIO_UTC.plusSeconds(1800);
        atendimento.registrarComparecimento(AtendimentoStatus.NAO_COMPARECEU, autor, quando, "nao avisou");
        assertEquals(AtendimentoStatus.NAO_COMPARECEU, atendimento.getStatus());
        assertEquals(quando, atendimento.getRegistradoEm());
        assertSame(autor, atendimento.getRegistradoPor());
        assertEquals("nao avisou", atendimento.getObservacao());
        assertEquals("Corte", atendimento.getServicoNome());
        assertEquals(0, new BigDecimal("50.00").compareTo(atendimento.getPrecoAcordado()));
        assertEquals(30, atendimento.getDuracaoMinutos());
        assertEquals(DEZ_HORAS, atendimento.getInicio());
    }

    @Test
    void correcaoSemObservacaoMantemAObservacaoAnterior() {
        Atendimento atendimento = atendimento(AtendimentoStatus.AGENDADO);
        atendimento.registrarComparecimento(AtendimentoStatus.NAO_COMPARECEU, autor(), INICIO_UTC, "faltou");
        atendimento.registrarComparecimento(AtendimentoStatus.REALIZADO, autor(), INICIO_UTC.plusSeconds(60), null);
        assertEquals(AtendimentoStatus.REALIZADO, atendimento.getStatus());
        assertEquals("faltou", atendimento.getObservacao());
        assertEquals(INICIO_UTC.plusSeconds(60), atendimento.getRegistradoEm());
    }

    @ParameterizedTest
    @CsvSource({"AGENDADO", "CONFIRMADO", "CANCELADO"})
    void recusaResultadoQueNaoEDeComparecimento(AtendimentoStatus resultado) {
        Atendimento atendimento = atendimento(AtendimentoStatus.AGENDADO);
        assertThrows(IllegalArgumentException.class,
                () -> atendimento.registrarComparecimento(resultado, autor(), INICIO_UTC, null));
        assertEquals(AtendimentoStatus.AGENDADO, atendimento.getStatus());
        assertNull(atendimento.getRegistradoEm());
    }

    private static Atendimento atendimento(AtendimentoStatus status) {
        Unidade unidade = new Unidade("Centro");
        Profissional ana = new Profissional("Ana", unidade);
        Servico corte = new Servico(unidade, "Corte", 30, new BigDecimal("50.00"));
        return new Atendimento(ana, corte, new Cliente("Joana"), DEZ_HORAS, status);
    }

    private static Usuario autor() {
        return new Usuario("Recepcao", "r@test.local", "r@test.local", "x",
                PerfilUsuario.RECEPCAO, EstadoConta.ATIVA, null, null);
    }
}
