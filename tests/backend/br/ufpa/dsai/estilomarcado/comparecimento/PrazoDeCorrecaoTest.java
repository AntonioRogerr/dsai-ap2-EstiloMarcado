package br.ufpa.dsai.estilomarcado.comparecimento;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.agendamento.PrazoDeCorrecao;
import br.ufpa.dsai.estilomarcado.agendamento.model.Atendimento;
import br.ufpa.dsai.estilomarcado.agendamento.model.AtendimentoStatus;

/** Fim do prazo de correcao do comparecimento, sem banco. */
class PrazoDeCorrecaoTest {

    private static final Instant REGISTRO = Instant.parse("2026-10-05T13:20:00Z");
    private final PrazoDeCorrecao doisDias = new PrazoDeCorrecao(Duration.ofHours(48));

    @Test
    void prazoPrecisaSerPositivo() {
        for (Duration prazo : new Duration[] {null, Duration.ZERO, Duration.ofHours(-1)}) {
            assertThrows(IllegalStateException.class, () -> new PrazoDeCorrecao(prazo));
        }
    }

    @Test
    void semRegistroNaoHaPrazo() {
        Atendimento aberto = AtendimentoComparecimentoTest.atendimento(AtendimentoStatus.AGENDADO);
        assertNull(doisDias.corrigivelAte(aberto));
        assertFalse(doisDias.encerrado(aberto, REGISTRO.plus(Duration.ofDays(30))));
    }

    @Test
    void prazoContaDoRegistro() {
        Atendimento registrado = registrado(REGISTRO);
        assertEquals(Instant.parse("2026-10-07T13:20:00Z"), doisDias.corrigivelAte(registrado));
    }

    @Test
    void ultimoInstanteAindaPermiteCorrigir() {
        Atendimento registrado = registrado(REGISTRO);
        Instant limite = REGISTRO.plus(Duration.ofHours(48));
        assertFalse(doisDias.encerrado(registrado, limite));
        assertTrue(doisDias.encerrado(registrado, limite.plusMillis(1)));
    }

    @Test
    void novoRegistroReiniciaOPrazo() {
        Atendimento registrado = registrado(REGISTRO);
        Instant correcao = REGISTRO.plus(Duration.ofHours(40));
        registrado.registrarComparecimento(AtendimentoStatus.NAO_COMPARECEU,
                AtendimentoComparecimentoTest.autor(), correcao, null);
        assertEquals(correcao.plus(Duration.ofHours(48)), doisDias.corrigivelAte(registrado));
        assertFalse(doisDias.encerrado(registrado, REGISTRO.plus(Duration.ofHours(60))));
    }

    @Test
    void prazoConfiguradoMaisCurto() {
        PrazoDeCorrecao umaHora = new PrazoDeCorrecao(Duration.ofHours(1));
        assertEquals(REGISTRO.plus(Duration.ofHours(1)), umaHora.corrigivelAte(registrado(REGISTRO)));
    }

    private static Atendimento registrado(Instant quando) {
        Atendimento atendimento = AtendimentoComparecimentoTest.atendimento(AtendimentoStatus.AGENDADO);
        atendimento.registrarComparecimento(AtendimentoStatus.REALIZADO,
                AtendimentoComparecimentoTest.autor(), quando, "cliente pontual");
        return atendimento;
    }
}
