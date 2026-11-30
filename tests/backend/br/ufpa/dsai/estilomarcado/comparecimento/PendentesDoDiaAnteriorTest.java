package br.ufpa.dsai.estilomarcado.comparecimento;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Pendentes do dia anterior, que a equipe ve ao abrir a agenda. No Centro:
 * Ana e Bruno atenderiam as 10:00 de segunda, e Ana tem um horario as 09:00
 * de terca. O relogio fica em terca, 09:30, em Sao Paulo.
 */
class PendentesDoDiaAnteriorTest extends CenarioDeComparecimento {

    private static final String FILIAL = "/api/unidades/{u}/comparecimentos/pendentes/dia-anterior";
    private static final String PAINEL = "/api/painel/comparecimentos/pendentes/dia-anterior";

    private long anaSegunda;
    private long brunoSegunda;

    @BeforeEach
    void segundaETerca() throws Exception {
        centro = equipe("Centro");
        anaSegunda = reserva(cliente("Joana"), centro, centro.ana(), DEZ_HORAS);
        brunoSegunda = reserva(cliente("Pedro"), centro, centro.bruno(), DEZ_HORAS);
        reserva(cliente("Rita"), centro, centro.ana(), SEGUNDA.plusDays(1).atTime(9, 0));
        chegarEm(SEGUNDA.plusDays(1).atTime(9, 30));
    }

    @Test
    void recepcaoVeOsPendentesDeOntemDaFilial() throws Exception {
        daFilial(centro.recepcao(), null)
                .andExpect(jsonPath("$.data").value("2026-10-05"))
                .andExpect(jsonPath("$.fusoHorario").value("America/Sao_Paulo"))
                .andExpect(jsonPath("$.itens.length()").value(2))
                .andExpect(jsonPath("$.itens[0].pendenteRegistro").value(true));
        Assertions.assertEquals(List.of(anaSegunda, brunoSegunda), ids(daFilial(centro.admin(), null)));
    }

    @Test
    void oQueJaFoiRegistradoSaiDaLista() throws Exception {
        registrar(centro.recepcao(), anaSegunda, "REALIZADO").andExpect(status().isOk());
        Assertions.assertEquals(List.of(brunoSegunda), ids(daFilial(centro.recepcao(), null)));
        registrar(centro.recepcao(), brunoSegunda, "NAO_COMPARECEU").andExpect(status().isOk());
        daFilial(centro.recepcao(), null).andExpect(jsonPath("$.itens.length()").value(0));
    }

    @Test
    void recepcaoFiltraPorProfissional() throws Exception {
        Assertions.assertEquals(List.of(brunoSegunda), ids(daFilial(centro.recepcao(), centro.bruno().getId())));
    }

    @Test
    void profissionalVeSoOsPropriosPendentesDeOntem() throws Exception {
        ResultActions resposta = como(centro.contaAna(), get(PAINEL)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("2026-10-05"));
        Assertions.assertEquals(List.of(anaSegunda), ids(resposta));
    }

    @Test
    void atendimentoDeHojeQueJaComecouNaoEntraNoDiaAnterior() throws Exception {
        chegarEm(SEGUNDA.plusDays(1).atTime(11, 0));
        Assertions.assertEquals(List.of(anaSegunda), ids(como(centro.contaAna(), get(PAINEL))));
    }

    @Test
    void ontemEContadoNoFusoDaFilial() throws Exception {
        RELOGIO.reiniciar();
        Equipe manaus = equipe("Manaus");
        jdbc.update("update unidade set fuso_horario='America/Manaus' where id=?", manaus.unidade().getId());
        long segundaEmManaus = reserva(cliente("Lia"), manaus, manaus.ana(), DEZ_HORAS);
        // 03:30 UTC de terca: ja e terca em Sao Paulo, mas ainda e segunda em Manaus.
        RELOGIO.irPara(Instant.parse("2026-10-06T03:30:00Z"));
        daFilial(centro.recepcao(), null).andExpect(jsonPath("$.data").value("2026-10-05"));
        como(manaus.recepcao(), get(FILIAL, manaus.unidade().getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("2026-10-04"))
                .andExpect(jsonPath("$.fusoHorario").value("America/Manaus"))
                .andExpect(jsonPath("$.itens.length()").value(0));
        como(manaus.contaAna(), get(PAINEL)).andExpect(jsonPath("$.data").value("2026-10-04"));
        // 05:00 UTC de terca: 01:00 de terca em Manaus.
        RELOGIO.irPara(Instant.parse("2026-10-06T05:00:00Z"));
        Assertions.assertEquals(List.of(segundaEmManaus),
                ids(como(manaus.recepcao(), get(FILIAL, manaus.unidade().getId()))));
    }

    @Test
    void soAEquipeDaPropriaFilialConsultaAFilial() throws Exception {
        como(cliente("Outra"), get(FILIAL, centro.unidade().getId())).andExpect(status().isForbidden());
        como(centro.contaAna(), get(FILIAL, centro.unidade().getId())).andExpect(status().isForbidden());
        Equipe norte = equipe("Norte");
        como(norte.recepcao(), get(FILIAL, centro.unidade().getId())).andExpect(status().isNotFound());
        mvc.perform(get(FILIAL, centro.unidade().getId())).andExpect(status().isUnauthorized());
    }

    @Test
    void soOProfissionalConsultaOPainel() throws Exception {
        for (Usuario quem : new Usuario[] {centro.recepcao(), centro.admin(), cliente("Outra")}) {
            como(quem, get(PAINEL)).andExpect(status().isForbidden());
        }
        mvc.perform(get(PAINEL)).andExpect(status().isUnauthorized());
    }

    private ResultActions daFilial(Usuario quem, Long profissionalId) throws Exception {
        var consulta = get(FILIAL, centro.unidade().getId());
        if (profissionalId != null) {
            consulta.param("profissionalId", profissionalId.toString());
        }
        return como(quem, consulta).andExpect(status().isOk());
    }

    private static List<Long> ids(ResultActions resposta) throws Exception {
        List<Number> ids = campo(resposta.andReturn(), "$.itens[*].id");
        return ids.stream().map(Number::longValue).toList();
    }
}
