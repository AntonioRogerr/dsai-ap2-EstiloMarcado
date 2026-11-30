package br.ufpa.dsai.estilomarcado.fidelidade;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/** Resumo publico das regras que valem agora. */
class ProgramaPublicoTest extends CenarioDeFidelidade {

    Usuario joana;

    @BeforeEach
    void montar() {
        montarEstabelecimentos();
        joana = cliente("Joana");
    }

    ResultActions publica(Equipe equipe) throws Exception {
        return como(joana, get(BASE + "/publica", estabelecimento(equipe)));
    }

    @Test
    void mostraSoARegraDeAgoraSemAutorNemMotivo() throws Exception {
        publicar(centro.admin(), centro, """
                {"pontosPorAtendimento": 10, "pontosPorFaixa": 1, "valorDaFaixa": 10, "motivo": "interno",
                 "bonus": [{"servicoId": %d, "pontos": 5}]}""".formatted(centro.corte().getId()))
                .andExpect(status().isCreated());
        publicar(centro.admin(), centro, "{\"vigenteDesde\": \"2026-11-01T03:00:00Z\", \"pontosPorAtendimento\": 99}")
                .andExpect(status().isCreated());
        publica(centro).andExpect(status().isOk())
                .andExpect(jsonPath("$.estabelecimentoId").value(estabelecimento(centro)))
                .andExpect(jsonPath("$.estabelecimentoNome").value("Centro"))
                .andExpect(jsonPath("$.programaAtivo").value(true))
                .andExpect(jsonPath("$.vigenteDesde").value("2026-10-01T12:00:00Z"))
                .andExpect(jsonPath("$.pontosPorAtendimento").value(10))
                .andExpect(jsonPath("$.valorDaFaixa").value(10.0))
                .andExpect(jsonPath("$.bonus[0].servicoNome").value("Corte"))
                .andExpect(jsonPath("$.bonus[0].pontos").value(5))
                .andExpect(jsonPath("$.motivo").doesNotExist())
                .andExpect(jsonPath("$.criadaPor").doesNotExist())
                .andExpect(jsonPath("$.numero").doesNotExist());
    }

    @Test
    void aVersaoProgramadaApareceQuandoComeca() throws Exception {
        publicar(centro.admin(), centro, "{\"pontosPorAtendimento\": 10}").andExpect(status().isCreated());
        publicar(centro.admin(), centro, "{\"vigenteDesde\": \"2026-11-01T03:00:00Z\", \"pontosPorAtendimento\": 20}")
                .andExpect(status().isCreated());
        RELOGIO.irPara(Instant.parse("2026-11-01T03:00:00Z"));
        publica(centro).andExpect(jsonPath("$.pontosPorAtendimento").value(20));
    }

    @Test
    void semVersaoOProgramaApareceInativo() throws Exception {
        publica(centro).andExpect(status().isOk())
                .andExpect(jsonPath("$.estabelecimentoNome").value("Centro"))
                .andExpect(jsonPath("$.programaAtivo").value(false))
                .andExpect(jsonPath("$.vigenteDesde").doesNotExist())
                .andExpect(jsonPath("$.pontosPorAtendimento").doesNotExist())
                .andExpect(jsonPath("$.bonus.length()").value(0));
    }

    @Test
    void naPausaOProgramaApareceInativo() throws Exception {
        publicar(centro.admin(), centro, "{\"pontosPorAtendimento\": 10}").andExpect(status().isCreated());
        publicar(centro.admin(), centro, "{\"vigenteDesde\": \"2026-10-02T12:00:00Z\", \"programaAtivo\": false}")
                .andExpect(status().isCreated());
        RELOGIO.irPara(Instant.parse("2026-10-02T12:00:00Z"));
        publica(centro).andExpect(jsonPath("$.programaAtivo").value(false))
                .andExpect(jsonPath("$.pontosPorAtendimento").doesNotExist());
    }

    @Test
    void estabelecimentoInexistenteOuSemFilialAtivaNaoEncontrado() throws Exception {
        como(joana, get(BASE + "/publica", 999_999L)).andExpect(status().isNotFound());
        jdbc.update("update unidade set ativa = false where estabelecimento_id = ?", estabelecimento(norte));
        publica(norte).andExpect(status().isNotFound());
    }

    @Test
    void semSessaoOResumoAbreMasAsRegrasDaEquipeNao() throws Exception {
        publicar(centro.admin(), centro, "{\"pontosPorAtendimento\": 10}").andExpect(status().isCreated());
        mvc.perform(get(BASE + "/publica", estabelecimento(centro))).andExpect(status().isOk())
                .andExpect(jsonPath("$.pontosPorAtendimento").value(10));
        mvc.perform(get(BASE + "/regras", estabelecimento(centro))).andExpect(status().isUnauthorized());
        mvc.perform(get(BASE + "/regras/vigente", estabelecimento(centro))).andExpect(status().isUnauthorized());
    }

    @Test
    void umaFilialAtivaBastaParaOProgramaSerPublico() throws Exception {
        jdbc.update("update unidade set ativa = false where id = ?", centro.unidade().getId());
        publica(centro).andExpect(status().isOk()).andExpect(jsonPath("$.estabelecimentoNome").value("Centro"));
    }
}
