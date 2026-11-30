package br.ufpa.dsai.estilomarcado.comparecimento;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Pendentes atrasados: os 7 dias anteriores a hoje, contados por dia. No
 * Centro ha reservas sem registro em 01/10 (fora da janela), 02/10, 05/10 (Ana
 * e Bruno), 06/10, 08/10 e hoje, 09/10. O relogio fica em 09/10, 09:30.
 */
class PendentesAtrasadosTest extends CenarioDeComparecimento {

    private static final String FILIAL = "/api/unidades/{u}/comparecimentos/pendentes/atrasados";
    private static final String PAINEL = "/api/painel/comparecimentos/pendentes/atrasados";
    private static final LocalDate HOJE_NO_TESTE = LocalDate.of(2026, 10, 9);

    private long anaSegunda;
    private long terca;

    @BeforeEach
    void semanaSemRegistro() throws Exception {
        centro = equipe("Centro");
        reserva(cliente("Fora"), centro, centro.ana(), HOJE.atTime(14, 0));
        reserva(cliente("Sexta"), centro, centro.ana(), LocalDate.of(2026, 10, 2).atTime(10, 0));
        anaSegunda = reserva(cliente("Joana"), centro, centro.ana(), DEZ_HORAS);
        reserva(cliente("Pedro"), centro, centro.bruno(), DEZ_HORAS);
        terca = reserva(cliente("Rita"), centro, centro.ana(), SEGUNDA.plusDays(1).atTime(9, 0));
        reserva(cliente("Quinta"), centro, centro.ana(), LocalDate.of(2026, 10, 8).atTime(9, 0));
        reserva(cliente("Hoje"), centro, centro.ana(), HOJE_NO_TESTE.atTime(9, 0));
        chegarEm(HOJE_NO_TESTE.atTime(9, 30));
    }

    @Test
    void contaOsPendentesPorDiaDoMaisRecenteAoMaisAntigo() throws Exception {
        daFilial(centro.recepcao(), null)
                .andExpect(jsonPath("$.de").value("2026-10-02"))
                .andExpect(jsonPath("$.ate").value("2026-10-08"))
                .andExpect(jsonPath("$.fusoHorario").value("America/Sao_Paulo"))
                .andExpect(jsonPath("$.total").value(5));
        Assertions.assertEquals(List.of("2026-10-08:1", "2026-10-06:1", "2026-10-05:2", "2026-10-02:1"),
                dias(daFilial(centro.admin(), null)));
    }

    @Test
    void registrarOuCancelarTiraDaContagem() throws Exception {
        registrar(centro.recepcao(), anaSegunda, "NAO_COMPARECEU").andExpect(status().isOk());
        RELOGIO.reiniciar();
        como(centro.recepcao(), post("/api/agendamentos/{id}/cancelamentos", terca)).andExpect(status().isOk());
        chegarEm(HOJE_NO_TESTE.atTime(9, 30));
        daFilial(centro.recepcao(), null).andExpect(jsonPath("$.total").value(3));
        Assertions.assertEquals(List.of("2026-10-08:1", "2026-10-05:1", "2026-10-02:1"),
                dias(daFilial(centro.recepcao(), null)));
    }

    @Test
    void filtroPorProfissionalNaFilial() throws Exception {
        Assertions.assertEquals(List.of("2026-10-05:1"), dias(daFilial(centro.recepcao(), centro.bruno().getId())));
    }

    @Test
    void profissionalContaSoAPropriaAgenda() throws Exception {
        ResultActions resposta = como(centro.contaAna(), get(PAINEL)).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4));
        Assertions.assertEquals(List.of("2026-10-08:1", "2026-10-06:1", "2026-10-05:1", "2026-10-02:1"),
                dias(resposta));
    }

    @Test
    void semPendentesDevolveListaVazia() throws Exception {
        Equipe norte = equipe("Norte");
        como(norte.recepcao(), get(FILIAL, norte.unidade().getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.dias.length()").value(0))
                .andExpect(jsonPath("$.ate").value("2026-10-08"));
    }

    @Test
    void janelaAndaComODia() throws Exception {
        chegarEm(LocalDate.of(2026, 10, 13).atTime(8, 0));
        daFilial(centro.recepcao(), null)
                .andExpect(jsonPath("$.de").value("2026-10-06"))
                .andExpect(jsonPath("$.ate").value("2026-10-12"));
        Assertions.assertEquals(List.of("2026-10-09:1", "2026-10-08:1", "2026-10-06:1"),
                dias(daFilial(centro.recepcao(), null)));
    }

    @Test
    void janelaSegueOFusoDaFilial() throws Exception {
        RELOGIO.reiniciar();
        Equipe manaus = equipe("Manaus");
        jdbc.update("update unidade set fuso_horario='America/Manaus' where id=?", manaus.unidade().getId());
        reserva(cliente("Lia"), manaus, manaus.ana(), LocalDate.of(2026, 10, 2).atTime(10, 0));
        reserva(cliente("Davi"), manaus, manaus.ana(), LocalDate.of(2026, 10, 9).atTime(10, 0));
        // 03:30 UTC de sabado, 10/10: ja e sabado em Sao Paulo, ainda sexta em Manaus.
        RELOGIO.irPara(java.time.Instant.parse("2026-10-10T03:30:00Z"));
        daFilial(centro.recepcao(), null).andExpect(jsonPath("$.ate").value("2026-10-09"));
        como(manaus.recepcao(), get(FILIAL, manaus.unidade().getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.fusoHorario").value("America/Manaus"))
                .andExpect(jsonPath("$.de").value("2026-10-02"))
                .andExpect(jsonPath("$.ate").value("2026-10-08"))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.dias[0].data").value("2026-10-02"));
        como(manaus.contaAna(), get(PAINEL)).andExpect(jsonPath("$.total").value(1));
    }

    @Test
    void permissoesIguaisAsDosPendentesPorPeriodo() throws Exception {
        como(cliente("Outra"), get(FILIAL, centro.unidade().getId())).andExpect(status().isForbidden());
        como(centro.contaAna(), get(FILIAL, centro.unidade().getId())).andExpect(status().isForbidden());
        como(equipe("Sul").admin(), get(FILIAL, centro.unidade().getId())).andExpect(status().isNotFound());
        for (Usuario quem : new Usuario[] {centro.recepcao(), centro.admin(), cliente("Mais")}) {
            como(quem, get(PAINEL)).andExpect(status().isForbidden());
        }
        mvc.perform(get(PAINEL)).andExpect(status().isUnauthorized());
        mvc.perform(get(FILIAL, centro.unidade().getId())).andExpect(status().isUnauthorized());
    }

    private ResultActions daFilial(Usuario quem, Long profissionalId) throws Exception {
        var consulta = get(FILIAL, centro.unidade().getId());
        if (profissionalId != null) {
            consulta.param("profissionalId", profissionalId.toString());
        }
        return como(quem, consulta).andExpect(status().isOk());
    }

    /** Dias como "data:total", na ordem da resposta. */
    private static List<String> dias(ResultActions resposta) throws Exception {
        List<String> datas = campo(resposta.andReturn(), "$.dias[*].data");
        List<Number> totais = campo(resposta.andReturn(), "$.dias[*].total");
        return java.util.stream.IntStream.range(0, datas.size())
                .mapToObj(i -> datas.get(i) + ":" + totais.get(i).longValue()).toList();
    }
}
