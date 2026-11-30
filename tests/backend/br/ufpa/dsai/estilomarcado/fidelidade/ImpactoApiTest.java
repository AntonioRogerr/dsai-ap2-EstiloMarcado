package br.ufpa.dsai.estilomarcado.fidelidade;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Impacto no Centro. A versao 1 (10 por atendimento) vale desde 01/10. Na
 * segunda, 05/10, a Joana teve tres Cortes de R$ 50,00: 09:00 realizado,
 * 10:00 realizado e 11:00 falta. Na terca, 06/10, 09:00, um realizado. No
 * Norte, outro estabelecimento, um realizado que nunca entra.
 */
class ImpactoApiTest extends CenarioDeFidelidade {

    static final String PROPOSTA = "{\"pontosPorFaixa\": 1, \"valorDaFaixa\": 20, \"limitePorAtendimento\": 1}";

    Usuario joana;

    @BeforeEach
    void montar() throws Exception {
        montarEstabelecimentos();
        joana = cliente("Joana");
        publicar(centro.admin(), centro, "{\"pontosPorAtendimento\": 10}").andExpect(status().isCreated());
        long nove = reserva(joana, SEGUNDA.atTime(9, 0));
        long dez = reserva(joana, SEGUNDA.atTime(10, 0));
        long onze = reserva(joana, SEGUNDA.atTime(11, 0));
        long terca = reserva(joana, SEGUNDA.plusDays(1).atTime(9, 0));
        long noNorte = id(reservar(joana, norte, norte.ana(), SEGUNDA.atTime(9, 0))
                .andExpect(status().isCreated()).andReturn());
        chegarEm(LocalDateTime.of(2026, 10, 7, 12, 0));
        registrar(nove, "REALIZADO");
        registrar(dez, "REALIZADO");
        registrar(onze, "NAO_COMPARECEU");
        registrar(terca, "REALIZADO");
        como(norte.recepcao(), post("/api/agendamentos/{id}/comparecimento", noNorte),
                "{\"resultado\":\"REALIZADO\"}").andExpect(status().isOk());
    }

    ResultActions impacto(Usuario quem, String de, String ate, String proposta) throws Exception {
        String json = "{\"de\": %s, \"ate\": %s, \"proposta\": %s}".formatted(
                de == null ? "null" : "\"" + de + "\"", ate == null ? "null" : "\"" + ate + "\"", proposta);
        return como(quem, post(BASE + "/impacto", estabelecimento(centro)), json);
    }

    @Test
    void comparaSoOsRealizadosDoEstabelecimentoNoPeriodo() throws Exception {
        impacto(centro.admin(), "2026-10-05", "2026-10-07", PROPOSTA).andExpect(status().isOk())
                .andExpect(jsonPath("$.de").value("2026-10-05"))
                .andExpect(jsonPath("$.total.atendimentos").value(3))
                .andExpect(jsonPath("$.total.atual").value(30))
                .andExpect(jsonPath("$.total.proposta").value(3))
                .andExpect(jsonPath("$.total.diferenca").value(-27))
                .andExpect(jsonPath("$.total.tetoNaProposta").value(3))
                .andExpect(jsonPath("$.porFilial.length()").value(1))
                .andExpect(jsonPath("$.porFilial[0].nome").value("Centro"))
                .andExpect(jsonPath("$.porServico[0].nome").value("Corte"))
                .andExpect(jsonPath("$.porDia.length()").value(3))
                .andExpect(jsonPath("$.porDia[0].numeros.atendimentos").value(2))
                .andExpect(jsonPath("$.porDia[1].numeros.atual").value(10))
                .andExpect(jsonPath("$.porDia[2].numeros.atendimentos").value(0));
    }

    @Test
    void periodoCortaPeloDiaLocalDoInicio() throws Exception {
        impacto(centro.recepcao(), "2026-10-06", "2026-10-06", PROPOSTA)
                .andExpect(jsonPath("$.total.atendimentos").value(1));
    }

    @Test
    void atendimentoAntesDaPrimeiraVersaoTemAtualZero() throws Exception {
        jdbc.update("update regra_fidelidade_versao set vigente_desde = '2026-10-06T00:00:00Z'");
        impacto(centro.admin(), "2026-10-05", "2026-10-06", "{\"pontosPorAtendimento\": 1}")
                .andExpect(jsonPath("$.total.atual").value(10))
                .andExpect(jsonPath("$.total.semPontosAtual").value(2))
                .andExpect(jsonPath("$.total.proposta").value(3));
    }

    @Test
    void nadaEGravado() throws Exception {
        impacto(centro.admin(), "2026-10-05", "2026-10-07", PROPOSTA).andExpect(status().isOk());
        assertEquals(1, contar("select count(*) from regra_fidelidade_versao"));
    }

    @Test
    void periodoInvalidoERecusado() throws Exception {
        impacto(centro.admin(), null, "2026-10-07", PROPOSTA).andExpect(status().isBadRequest());
        impacto(centro.admin(), "2026-10-08", "2026-10-07", PROPOSTA).andExpect(status().isBadRequest());
        impacto(centro.admin(), "2026-07-01", "2026-10-01", PROPOSTA).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("periodo de ate 92 dias obrigatorio"));
        impacto(centro.admin(), "2026-07-02", "2026-10-01", PROPOSTA).andExpect(status().isOk());
    }

    @Test
    void propostaObrigatoriaEValidada() throws Exception {
        impacto(centro.admin(), "2026-10-05", "2026-10-07", "null").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("proposta obrigatoria"));
        impacto(centro.admin(), "2026-10-05", "2026-10-07", "{}").andExpect(status().isBadRequest());
        impacto(centro.admin(), "2026-10-05", "2026-10-07",
                "{\"bonus\": [{\"servicoId\": %d, \"pontos\": 1}]}".formatted(norte.corte().getId()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void soAEquipeDoEstabelecimentoConsulta() throws Exception {
        impacto(adminDoCentroSul, "2026-10-05", "2026-10-07", PROPOSTA).andExpect(status().isOk());
        impacto(centro.contaAna(), "2026-10-05", "2026-10-07", PROPOSTA).andExpect(status().isForbidden());
        impacto(joana, "2026-10-05", "2026-10-07", PROPOSTA).andExpect(status().isForbidden());
        impacto(norte.admin(), "2026-10-05", "2026-10-07", PROPOSTA).andExpect(status().isNotFound());
    }
}
