package br.ufpa.dsai.estilomarcado.fidelidade;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Cancelamento de versoes programadas. A versao 1 vale desde agora (01/10) e
 * a versao 2 esta programada para 01/11.
 */
class CancelamentoDeVersaoTest extends CenarioDeFidelidade {

    static final String NOVEMBRO = "2026-11-01T03:00:00Z";

    @BeforeEach
    void montar() throws Exception {
        montarEstabelecimentos();
        publicar(centro.admin(), centro, "{\"pontosPorAtendimento\": 10}").andExpect(status().isCreated());
        publicar(centro.admin(), centro, "{\"vigenteDesde\": \"" + NOVEMBRO + "\", \"pontosPorAtendimento\": 20}")
                .andExpect(status().isCreated());
    }

    ResultActions cancelar(Usuario quem, int numero) throws Exception {
        return como(quem, delete(BASE + "/regras/{n}", estabelecimento(centro), numero));
    }

    @Test
    void cancelaAVersaoProgramadaEAAnteriorVoltaASerSemFim() throws Exception {
        cancelar(centro.admin(), 2).andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value(2))
                .andExpect(jsonPath("$.situacao").value("CANCELADA"))
                .andExpect(jsonPath("$.canceladaPor").value("administrador"))
                .andExpect(jsonPath("$.canceladaEm").value("2026-10-01T12:00:00Z"))
                .andExpect(jsonPath("$.vigenteAte").doesNotExist());
        historico(centro.admin(), centro)
                .andExpect(jsonPath("$[0].situacao").value("CANCELADA"))
                .andExpect(jsonPath("$[1].situacao").value("VIGENTE"))
                .andExpect(jsonPath("$[1].vigenteAte").doesNotExist());
    }

    @Test
    void depoisDoCancelamentoOMesmoInicioPodeSerPublicadoComNumeroNovo() throws Exception {
        cancelar(centro.admin(), 2).andExpect(status().isOk());
        publicar(centro.admin(), centro, "{\"vigenteDesde\": \"" + NOVEMBRO + "\", \"pontosPorAtendimento\": 15}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.numero").value(3))
                .andExpect(jsonPath("$.situacao").value("PROGRAMADA"));
        historico(centro.admin(), centro)
                .andExpect(jsonPath("$[2].vigenteAte").value(NOVEMBRO));
    }

    @Test
    void versaoVigenteNaoPodeSerCancelada() throws Exception {
        cancelar(centro.admin(), 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensagem").value(
                        "versao 1 ja comecou; publique uma nova versao para mudar a regra"));
    }

    @Test
    void versaoProgramadaNaoPodeMaisSerCanceladaQuandoComeca() throws Exception {
        RELOGIO.irPara(Instant.parse(NOVEMBRO));
        cancelar(centro.admin(), 2).andExpect(status().isConflict());
        RELOGIO.irPara(Instant.parse(NOVEMBRO).minusSeconds(1));
        cancelar(centro.admin(), 2).andExpect(status().isOk());
    }

    @Test
    void cancelarDuasVezesEConflito() throws Exception {
        cancelar(centro.admin(), 2).andExpect(status().isOk());
        cancelar(centro.admin(), 2).andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensagem").value("versao 2 ja cancelada"));
    }

    @Test
    void versaoInexistenteNaoEncontrada() throws Exception {
        cancelar(centro.admin(), 9).andExpect(status().isNotFound());
    }

    @Test
    void soOGestorCancela() throws Exception {
        cancelar(centro.recepcao(), 2).andExpect(status().isForbidden());
        cancelar(adminDoCentroSul, 2).andExpect(status().isForbidden());
        cancelar(norte.admin(), 2).andExpect(status().isNotFound());
        assertEquals(0, contar("select count(*) from regra_fidelidade_versao where cancelada_em is not null"));
    }
}
