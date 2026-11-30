package br.ufpa.dsai.estilomarcado.fidelidade;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Publicacao de versoes pela API, numeracao, vigencia calculada e historico. */
class PublicacaoDeVersaoTest extends CenarioDeFidelidade {

    @BeforeEach
    void montar() {
        montarEstabelecimentos();
    }

    @Test
    void publicaAVersaoVigenteAgoraComBonusNomeados() throws Exception {
        long degrade = variacao(centro.corte().getId(), "Degrade");
        publicar(centro.admin(), centro, """
                {"pontosPorAtendimento": 10, "pontosPorFaixa": 1, "valorDaFaixa": 10,
                 "limitePorAtendimento": 200, "motivo": "  Lancamento  ",
                 "bonus": [{"servicoId": %d, "pontos": 5}, {"servicoId": %d, "variacaoId": %d, "pontos": 15}]}
                """.formatted(centro.corte().getId(), centro.corte().getId(), degrade))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.numero").value(1))
                .andExpect(jsonPath("$.situacao").value("VIGENTE"))
                .andExpect(jsonPath("$.vigenteDesde").value("2026-10-01T12:00:00Z"))
                .andExpect(jsonPath("$.vigenteAte").doesNotExist())
                .andExpect(jsonPath("$.programaAtivo").value(true))
                .andExpect(jsonPath("$.pontosPorAtendimento").value(10))
                .andExpect(jsonPath("$.valorDaFaixa").value(10.0))
                .andExpect(jsonPath("$.limitePorAtendimento").value(200))
                .andExpect(jsonPath("$.motivo").value("Lancamento"))
                .andExpect(jsonPath("$.criadaPor").value("administrador"))
                .andExpect(jsonPath("$.bonus[0].servicoNome").value("Corte"))
                .andExpect(jsonPath("$.bonus[0].variacaoNome").doesNotExist())
                .andExpect(jsonPath("$.bonus[1].variacaoId").value(degrade))
                .andExpect(jsonPath("$.bonus[1].variacaoNome").value("Degrade"))
                .andExpect(jsonPath("$.bonus[1].pontos").value(15));
        assertEquals(2, contar("select count(*) from regra_fidelidade_bonus"));
    }

    @Test
    void versaoFuturaFicaProgramadaEEncerraAAnteriorNoInicioDela() throws Exception {
        publicar(centro.admin(), centro, "{\"pontosPorAtendimento\": 10}").andExpect(status().isCreated());
        publicar(centro.admin(), centro, "{\"vigenteDesde\": \"2026-11-01T03:00:00Z\", \"pontosPorAtendimento\": 20}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.numero").value(2))
                .andExpect(jsonPath("$.situacao").value("PROGRAMADA"));
        historico(centro.recepcao(), centro).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].numero").value(2))
                .andExpect(jsonPath("$[0].vigenteAte").doesNotExist())
                .andExpect(jsonPath("$[1].numero").value(1))
                .andExpect(jsonPath("$[1].situacao").value("VIGENTE"))
                .andExpect(jsonPath("$[1].vigenteAte").value("2026-11-01T03:00:00Z"));
    }

    @Test
    void quandoAFuturaComecaAAnteriorPassaAEncerrada() throws Exception {
        publicar(centro.admin(), centro, "{\"pontosPorAtendimento\": 10}").andExpect(status().isCreated());
        publicar(centro.admin(), centro, "{\"vigenteDesde\": \"2026-11-01T03:00:00Z\", \"pontosPorAtendimento\": 20}")
                .andExpect(status().isCreated());
        RELOGIO.irPara(java.time.Instant.parse("2026-11-01T03:00:00Z"));
        historico(centro.admin(), centro).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].situacao").value("VIGENTE"))
                .andExpect(jsonPath("$[1].situacao").value("ENCERRADA"));
    }

    @Test
    void pausaEUmaVersaoComoOutra() throws Exception {
        publicar(centro.admin(), centro, "{\"pontosPorAtendimento\": 10}").andExpect(status().isCreated());
        publicar(centro.admin(), centro, "{\"vigenteDesde\": \"2026-10-02T12:00:00Z\", \"programaAtivo\": false,"
                + " \"motivo\": \"reforma\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.programaAtivo").value(false))
                .andExpect(jsonPath("$.pontosPorAtendimento").value(0))
                .andExpect(jsonPath("$.bonus.length()").value(0));
    }

    @Test
    void cadaEstabelecimentoTemSuaPropriaNumeracao() throws Exception {
        publicar(centro.admin(), centro, "{\"pontosPorAtendimento\": 10}").andExpect(status().isCreated());
        publicar(norte.admin(), norte, "{\"pontosPorAtendimento\": 3}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.numero").value(1));
        historico(norte.recepcao(), norte).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].pontosPorAtendimento").value(3));
    }

    @Test
    void inicioRepetidoERecusadoComConflito() throws Exception {
        String futura = "{\"vigenteDesde\": \"2026-11-01T03:00:00Z\", \"pontosPorAtendimento\": 20}";
        publicar(centro.admin(), centro, futura).andExpect(status().isCreated());
        publicar(centro.admin(), centro, futura).andExpect(status().isConflict());
        assertEquals(1, contar("select count(*) from regra_fidelidade_versao"));
    }

    @Test
    void inicioNoPassadoEPropostaInvalidaSaoRecusados() throws Exception {
        publicar(centro.admin(), centro, "{\"vigenteDesde\": \"2026-09-30T12:00:00Z\", \"pontosPorAtendimento\": 1}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("a vigencia nao pode comecar no passado"));
        publicar(centro.admin(), centro, "{\"pontosPorFaixa\": 5}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("valorDaFaixa obrigatorio quando ha pontosPorFaixa"));
        publicar(centro.admin(), centro, "{}").andExpect(status().isBadRequest());
        assertEquals(0, contar("select count(*) from regra_fidelidade_versao"));
    }

    @Test
    void bonusDeServicoDeOutroEstabelecimentoNaoGravaNada() throws Exception {
        publicar(centro.admin(), centro, "{\"bonus\": [{\"servicoId\": %d, \"pontos\": 5}]}"
                .formatted(norte.corte().getId()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("servico " + norte.corte().getId()
                        + " nao pertence ao estabelecimento"));
        assertEquals(0, contar("select count(*) from regra_fidelidade_versao"));
    }

    @Test
    void consultaUmaVersaoPeloNumero() throws Exception {
        publicar(centro.admin(), centro, "{\"pontosPorAtendimento\": 10}").andExpect(status().isCreated());
        como(centro.recepcao(), get(BASE + "/regras/1", estabelecimento(centro)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value(1))
                .andExpect(jsonPath("$.situacao").value("VIGENTE"));
        como(centro.recepcao(), get(BASE + "/regras/2", estabelecimento(centro)))
                .andExpect(status().isNotFound());
    }

    @Test
    void historicoVazioEUmaListaVazia() throws Exception {
        historico(centro.admin(), centro).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }
}
