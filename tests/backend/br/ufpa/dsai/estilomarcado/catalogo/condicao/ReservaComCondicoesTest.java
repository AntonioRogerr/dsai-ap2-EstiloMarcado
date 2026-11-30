package br.ufpa.dsai.estilomarcado.catalogo.condicao;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * A reserva grava no snapshot as condicoes efetivas de quem atende, e nada que
 * mude depois no catalogo altera reservas feitas. Ana usa as condicoes do
 * Corte (30 min, R$ 50,00); Bruno cobra R$ 80,00 e leva 60 min.
 */
class ReservaComCondicoesTest extends CenarioDeCondicoes {

    Usuario joana;

    @BeforeEach
    void brunoMaisCaroEMaisDemorado() {
        joana = cliente("Joana");
        condicao(centro.bruno(), new BigDecimal("80.00"), 60, null);
    }

    @Test
    void reservaGravaPrecoEDuracaoDoProfissionalEscolhido() throws Exception {
        long doBruno = id(reservar(joana, centro, centro.bruno(), SEGUNDA.atTime(9, 0))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.precoAcordado").value(80.0))
                .andExpect(jsonPath("$.fim").value("2026-10-05T10:00:00"))
                .andReturn());
        long daAna = id(reservar(joana, centro, centro.ana(), SEGUNDA.atTime(9, 0))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.precoAcordado").value(50.0))
                .andExpect(jsonPath("$.fim").value("2026-10-05T09:30:00"))
                .andReturn());

        assertEquals(60, duracaoGravada(doBruno));
        assertEquals(30, duracaoGravada(daAna));
    }

    @Test
    void alterarOPrecoNoCatalogoNaoMudaOPrecoAcordadoDeReservaFeita() throws Exception {
        long daAna = id(reservar(joana, centro, centro.ana(), SEGUNDA.atTime(10, 0)).andReturn());
        long doBruno = id(reservar(joana, centro, centro.bruno(), SEGUNDA.atTime(10, 0)).andReturn());

        jdbc.update("update servico set preco = 99.90, duracao_minutos = 45 where id = ?", centro.corte().getId());
        jdbc.update("update condicao_profissional_servico set preco = 120, duracao_minutos = 90"
                + " where profissional_id = ?", centro.bruno().getId());

        assertEquals(0, new BigDecimal("50.00").compareTo(precoGravado(daAna)));
        assertEquals(0, new BigDecimal("80.00").compareTo(precoGravado(doBruno)));
        assertEquals(30, duracaoGravada(daAna));
        assertEquals(60, duracaoGravada(doBruno));
        reservar(joana, centro, centro.bruno(), SEGUNDA.atTime(14, 0))
                .andExpect(jsonPath("$.precoAcordado").value(120.0))
                .andExpect(jsonPath("$.fim").value("2026-10-05T15:30:00"));
    }

    @Test
    void horarioQueSoCabeNaDuracaoDoServicoNaoEReservadoComOProfissionalMaisLento() throws Exception {
        reservar(joana, centro, centro.bruno(), SEGUNDA.atTime(11, 30)).andExpect(status().isConflict());
        reservar(joana, centro, centro.ana(), SEGUNDA.atTime(11, 30)).andExpect(status().isCreated());
        assertEquals(1, contar("select count(*) from atendimento"));
    }

    @Test
    void duracaoDoProfissionalOcupaAAgendaDeleNaDisputaComOutraReserva() throws Exception {
        reservar(joana, centro, centro.bruno(), SEGUNDA.atTime(9, 0)).andExpect(status().isCreated());

        reservar(cliente("Pedro"), centro, centro.bruno(), SEGUNDA.atTime(9, 30)).andExpect(status().isConflict());
        reservar(cliente("Pedro"), centro, centro.bruno(), SEGUNDA.atTime(10, 0)).andExpect(status().isCreated());
    }

    @Test
    void reagendarMantemADuracaoAcordadaMesmoComCondicaoNova() throws Exception {
        long reserva = id(reservar(joana, centro, centro.bruno(), SEGUNDA.atTime(9, 0)).andReturn());
        jdbc.update("update condicao_profissional_servico set duracao_minutos = 15 where profissional_id = ?",
                centro.bruno().getId());

        como(joana, patch("/api/agendamentos/{id}/reagendamento", reserva), "{\"inicio\":\"2026-10-05T14:00:00\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fim").value("2026-10-05T15:00:00"))
                .andExpect(jsonPath("$.precoAcordado").value(80.0));
    }

    private int duracaoGravada(long atendimento) {
        return jdbc.queryForObject("select duracao_minutos from atendimento where id = ?", Integer.class, atendimento);
    }

    private BigDecimal precoGravado(long atendimento) {
        return jdbc.queryForObject("select preco_acordado from atendimento where id = ?", BigDecimal.class,
                atendimento);
    }
}
