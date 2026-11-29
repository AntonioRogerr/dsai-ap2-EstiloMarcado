package br.ufpa.dsai.estilomarcado.comparecimento;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import br.ufpa.dsai.estilomarcado.regressao.CenarioDeAgenda;

/**
 * Restricoes da V100 no banco real: status novos, registro coerente com o
 * resultado e ocupacao mantida para atendimentos com resultado.
 */
class MigracaoComparecimentoTest extends CenarioDeAgenda {

    @Test
    void aceitaOsStatusNovosComRegistroERecusaStatusDesconhecido() throws Exception {
        Equipe centro = equipe("Centro");
        long id = id(reservar(cliente("Joana"), centro, centro.ana(), SEGUNDA.atTime(10, 0))
                .andExpect(status().isCreated()).andReturn());
        jdbc.update("update atendimento set status='REALIZADO', registrado_em=now(), registrado_por=? where id=?",
                centro.recepcao().getId(), id);
        jdbc.update("update atendimento set status='NAO_COMPARECEU' where id=?", id);
        assertEquals("NAO_COMPARECEU", jdbc.queryForObject("select status from atendimento where id=?",
                String.class, id));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("update atendimento set status='FALTOU' where id=?", id));
    }

    @Test
    void resultadoSemRegistroERegistroSemResultadoSaoRecusados() throws Exception {
        Equipe centro = equipe("Centro");
        long id = id(reservar(cliente("Joana"), centro, centro.ana(), SEGUNDA.atTime(10, 0))
                .andExpect(status().isCreated()).andReturn());
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("update atendimento set status='REALIZADO' where id=?", id));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("update atendimento set status='NAO_COMPARECEU', registrado_em=now() where id=?", id));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("update atendimento set registrado_em=now(), registrado_por=? where id=?",
                        centro.recepcao().getId(), id));
        assertEquals("AGENDADO", jdbc.queryForObject("select status from atendimento where id=?", String.class, id));
    }

    @Test
    void atendimentoComResultadoContinuaOcupandoOHorario() throws Exception {
        Equipe centro = equipe("Centro");
        long id = id(reservar(cliente("Joana"), centro, centro.ana(), SEGUNDA.atTime(10, 0))
                .andExpect(status().isCreated()).andReturn());
        for (String resultado : new String[] {"REALIZADO", "NAO_COMPARECEU"}) {
            jdbc.update("update atendimento set status=?, registrado_em=now(), registrado_por=? where id=?",
                    resultado, centro.recepcao().getId(), id);
            assertEquals(Boolean.TRUE, jdbc.queryForObject("select ativa from agenda_ocupacao "
                    + "where origem_tipo='ATENDIMENTO' and origem_id=?", Boolean.class, id));
            assertFalse(inicios(centro, centro.corte(), SEGUNDA, centro.ana()).contains("2026-10-05T10:00:00"));
            reservar(cliente("Pedro"), centro, centro.ana(), SEGUNDA.atTime(10, 0))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("HORARIO_INDISPONIVEL"));
            assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                    insert into atendimento(profissional_id,servico_id,cliente_id,inicio,status,
                        duracao_minutos,intervalo_minutos,servico_nome,preco_acordado,fuso_horario_agendamento)
                    select profissional_id,servico_id,cliente_id,inicio + interval '15 minutes','AGENDADO',
                        duracao_minutos,intervalo_minutos,servico_nome,preco_acordado,fuso_horario_agendamento
                    from atendimento where id=?
                    """, id));
        }
        assertEquals(1, contar("select count(*) from atendimento"));
    }

    @Test
    void cancelamentoContinuaLiberandoOHorario() throws Exception {
        Equipe centro = equipe("Centro");
        long id = id(reservar(cliente("Joana"), centro, centro.ana(), SEGUNDA.atTime(10, 0))
                .andExpect(status().isCreated()).andReturn());
        jdbc.update("update atendimento set status='CANCELADO' where id=?", id);
        assertEquals(Boolean.FALSE, jdbc.queryForObject("select ativa from agenda_ocupacao "
                + "where origem_tipo='ATENDIMENTO' and origem_id=?", Boolean.class, id));
        assertTrue(inicios(centro, centro.corte(), SEGUNDA, centro.ana()).contains("2026-10-05T10:00:00"));
    }

    @Test
    void eventoDeAgendamentoGuardaMotivo() throws Exception {
        Equipe centro = equipe("Centro");
        long id = id(reservar(cliente("Joana"), centro, centro.ana(), SEGUNDA.atTime(10, 0))
                .andExpect(status().isCreated()).andReturn());
        jdbc.update("update agendamento_evento set motivo='teste do motivo' where atendimento_id=?", id);
        assertEquals("teste do motivo", jdbc.queryForObject(
                "select motivo from agendamento_evento where atendimento_id=?", String.class, id));
    }
}
