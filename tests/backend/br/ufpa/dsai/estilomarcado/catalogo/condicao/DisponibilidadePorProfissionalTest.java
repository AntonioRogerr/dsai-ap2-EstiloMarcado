package br.ufpa.dsai.estilomarcado.catalogo.condicao;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.regressao.CenarioDeAgenda;

/**
 * Consulta publica de horarios com duracoes diferentes por profissional, com
 * PostgreSQL real: Ana faz o Corte no tempo do servico (30 min) e Bruno tem
 * condicoes proprias.
 */
class DisponibilidadePorProfissionalTest extends CenarioDeAgenda {

    Equipe centro;

    @BeforeEach
    void filial() {
        centro = equipe("Centro");
    }

    @Test
    void cadaProfissionalOfereceHorariosComAPropriaDuracao() throws Exception {
        condicao(centro.bruno(), null, 60, null);

        List<String> daAna = inicios(centro, centro.corte(), SEGUNDA, centro.ana());
        List<String> doBruno = inicios(centro, centro.corte(), SEGUNDA, centro.bruno());

        assertTrue(daAna.contains("2026-10-05T11:30:00"), "30 min cabem ate 12:00");
        assertFalse(doBruno.contains("2026-10-05T11:30:00"), "60 min nao cabem as 11:30");
        assertTrue(doBruno.contains("2026-10-05T11:00:00"));
        horarios(centro, centro.corte(), SEGUNDA, centro.bruno())
                .andExpect(jsonPath("$.horarios[0].inicio").value("2026-10-05T09:00:00"))
                .andExpect(jsonPath("$.horarios[0].fim").value("2026-10-05T10:00:00"));
        horarios(centro, centro.corte(), SEGUNDA, centro.ana())
                .andExpect(jsonPath("$.horarios[0].fim").value("2026-10-05T09:30:00"));
    }

    @Test
    void consultaSemFiltroMisturaAsDuracoesDeCadaProfissional() throws Exception {
        condicao(centro.bruno(), null, 60, null);

        horarios(centro, centro.corte(), SEGUNDA, null)
                .andExpect(jsonPath("$.horarios[?(@.profissionalId == " + centro.ana().getId()
                        + " && @.inicio == '2026-10-05T09:00:00')].fim").value(contem("2026-10-05T09:30:00")))
                .andExpect(jsonPath("$.horarios[?(@.profissionalId == " + centro.bruno().getId()
                        + " && @.inicio == '2026-10-05T09:00:00')].fim").value(contem("2026-10-05T10:00:00")));
    }

    @Test
    void intervaloProprioAfastaOProximoHorarioDoProfissional() throws Exception {
        condicao(centro.bruno(), null, 30, 15);
        reservar(cliente("Joana"), centro, centro.bruno(), SEGUNDA.atTime(9, 0)).andExpect(status().isCreated());

        List<String> doBruno = inicios(centro, centro.corte(), SEGUNDA, centro.bruno());
        List<String> daAna = inicios(centro, centro.corte(), SEGUNDA, centro.ana());

        assertFalse(doBruno.contains("2026-10-05T09:30:00"), "intervalo de 15 min depois do atendimento");
        assertTrue(doBruno.contains("2026-10-05T09:45:00"));
        assertTrue(daAna.contains("2026-10-05T09:00:00"), "a agenda da Ana nao muda");
    }

    @Test
    void semCondicoesPropriasTudoContinuaComoAntes() throws Exception {
        horarios(centro, centro.corte(), SEGUNDA, null)
                .andExpect(jsonPath("$.horarios[0].fim").value("2026-10-05T09:30:00"))
                .andExpect(jsonPath("$.horarios[1].fim").value("2026-10-05T09:30:00"));
        assertEquals(inicios(centro, centro.corte(), SEGUNDA, centro.ana()),
                inicios(centro, centro.corte(), SEGUNDA, centro.bruno()));
    }

    private void condicao(br.ufpa.dsai.estilomarcado.catalogo.model.Profissional profissional,
                          java.math.BigDecimal preco, Integer duracao, Integer intervalo) {
        jdbc.update("insert into condicao_profissional_servico(servico_id, profissional_id, preco, duracao_minutos,"
                        + " intervalo_minutos) values (?, ?, ?, ?, ?)",
                centro.corte().getId(), profissional.getId(), preco, duracao, intervalo);
    }

    private static org.hamcrest.Matcher<Iterable<? super String>> contem(String valor) {
        return org.hamcrest.Matchers.hasItem(valor);
    }
}
