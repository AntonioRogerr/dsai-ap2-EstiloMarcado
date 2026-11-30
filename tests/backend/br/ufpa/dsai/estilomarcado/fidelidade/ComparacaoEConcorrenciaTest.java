package br.ufpa.dsai.estilomarcado.fidelidade;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.regressao.Largada;

/** Comparacao entre versoes pela API e publicacoes simultaneas no mesmo estabelecimento. */
class ComparacaoEConcorrenciaTest extends CenarioDeFidelidade {

    @BeforeEach
    void montar() {
        montarEstabelecimentos();
    }

    ResultActions comparar(Usuario quem, int de, int para) throws Exception {
        return como(quem, get(BASE + "/regras/{de}/comparacao/{para}", estabelecimento(centro), de, para));
    }

    @Test
    void comparaCamposEBonusDeDuasVersoesPublicadas() throws Exception {
        long corte = centro.corte().getId();
        publicar(centro.admin(), centro, "{\"pontosPorAtendimento\": 10, \"bonus\": [{\"servicoId\": %d, \"pontos\": 5}]}"
                .formatted(corte)).andExpect(status().isCreated());
        publicar(centro.admin(), centro, """
                {"vigenteDesde": "2026-11-01T03:00:00Z", "pontosPorAtendimento": 10, "pontosPorFaixa": 1,
                 "valorDaFaixa": 10, "bonus": [{"servicoId": %d, "pontos": 8}]}""".formatted(corte))
                .andExpect(status().isCreated());
        comparar(centro.recepcao(), 1, 2).andExpect(status().isOk())
                .andExpect(jsonPath("$.de").value(1))
                .andExpect(jsonPath("$.para").value(2))
                .andExpect(jsonPath("$.campos.length()").value(2))
                .andExpect(jsonPath("$.campos[0].campo").value("pontosPorFaixa"))
                .andExpect(jsonPath("$.campos[0].antes").value(0))
                .andExpect(jsonPath("$.campos[0].depois").value(1))
                .andExpect(jsonPath("$.campos[1].campo").value("valorDaFaixa"))
                .andExpect(jsonPath("$.campos[1].antes").doesNotExist())
                .andExpect(jsonPath("$.bonus[0].alvo").value("Corte"))
                .andExpect(jsonPath("$.bonus[0].antes").value(5))
                .andExpect(jsonPath("$.bonus[0].depois").value(8));
    }

    @Test
    void versaoCanceladaTambemPodeSerComparada() throws Exception {
        publicar(centro.admin(), centro, "{\"pontosPorAtendimento\": 10}").andExpect(status().isCreated());
        publicar(centro.admin(), centro, "{\"vigenteDesde\": \"2026-11-01T03:00:00Z\", \"programaAtivo\": false}")
                .andExpect(status().isCreated());
        como(centro.admin(), delete(BASE + "/regras/2", estabelecimento(centro))).andExpect(status().isOk());
        comparar(centro.admin(), 1, 2).andExpect(status().isOk())
                .andExpect(jsonPath("$.campos[0].campo").value("programaAtivo"))
                .andExpect(jsonPath("$.campos[0].depois").value(false));
    }

    @Test
    void versaoInexistenteEAcessoSeguemOHistorico() throws Exception {
        publicar(centro.admin(), centro, "{\"pontosPorAtendimento\": 10}").andExpect(status().isCreated());
        comparar(centro.admin(), 1, 1).andExpect(status().isOk()).andExpect(jsonPath("$.campos.length()").value(0));
        comparar(centro.admin(), 1, 7).andExpect(status().isNotFound());
        comparar(centro.contaAna(), 1, 1).andExpect(status().isForbidden());
        comparar(norte.admin(), 1, 1).andExpect(status().isNotFound());
    }

    @Test
    void publicacoesSimultaneasRecebemNumerosDiferentes() throws Exception {
        List<Integer> respostas = Largada.disputar(6, i -> publicar(centro.admin(), centro,
                "{\"vigenteDesde\": \"2026-11-%02dT03:00:00Z\", \"pontosPorAtendimento\": %d}".formatted(i + 1, i + 1))
                .andReturn().getResponse().getStatus());
        assertEquals(List.of(201, 201, 201, 201, 201, 201), respostas);
        assertEquals(List.of(1, 2, 3, 4, 5, 6), jdbc.queryForList(
                "select numero from regra_fidelidade_versao order by numero", Integer.class));
    }

    @Test
    void publicacoesSimultaneasComOMesmoInicioGravamUmaSo() throws Exception {
        List<Integer> respostas = Largada.disputar(5, i -> publicar(centro.admin(), centro,
                "{\"vigenteDesde\": \"2026-11-01T03:00:00Z\", \"pontosPorAtendimento\": %d}".formatted(i + 1))
                .andReturn().getResponse().getStatus());
        assertEquals(1, respostas.stream().filter(s -> s == 201).count());
        assertEquals(4, respostas.stream().filter(s -> s == 409).count());
        assertEquals(1, contar("select count(*) from regra_fidelidade_versao"));
    }

    @Test
    void estabelecimentosDiferentesNaoSeBloqueiam() throws Exception {
        List<Integer> respostas = Largada.disputar(2, i -> publicar(i == 0 ? centro.admin() : norte.admin(),
                i == 0 ? centro : norte, "{\"pontosPorAtendimento\": 10}").andReturn().getResponse().getStatus());
        assertEquals(List.of(201, 201), respostas);
        assertEquals(List.of(1, 1), jdbc.queryForList(
                "select numero from regra_fidelidade_versao order by estabelecimento_id", Integer.class));
    }
}
