package br.ufpa.dsai.estilomarcado.fidelidade;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * A regra aplicada e a vigente no inicio do atendimento, de ponta a ponta. A
 * versao 1 (10 pontos) vale desde 01/10; a versao 2 (20 pontos) comeca na
 * segunda, 05/10, as 10:30 em Sao Paulo (13:30Z).
 */
class CenariosDeVigenciaTest extends CenarioDeFidelidade {

    static final String V1 = "{\"pontosPorAtendimento\": 10}";
    static final String V2 = "{\"vigenteDesde\": \"2026-10-05T13:30:00Z\", \"pontosPorAtendimento\": 20}";

    Usuario joana;

    @BeforeEach
    void montar() throws Exception {
        montarEstabelecimentos();
        joana = cliente("Joana");
        publicar(centro.admin(), centro, V1).andExpect(status().isCreated());
        publicar(centro.admin(), centro, V2).andExpect(status().isCreated());
    }

    void esperar(long atendimento, int versao, int total) throws Exception {
        previstos(joana, atendimento).andExpect(status().isOk())
                .andExpect(jsonPath("$.versao").value(versao))
                .andExpect(jsonPath("$.total").value(total));
    }

    @Test
    void atendimentosDoMesmoDiaAntesEDepoisDaTrocaUsamVersoesDiferentes() throws Exception {
        long antes = reserva(joana, SEGUNDA.atTime(10, 0));
        long noInicio = reserva(joana, SEGUNDA.atTime(10, 30));
        long depois = reserva(joana, SEGUNDA.atTime(14, 0));
        chegarEm(SEGUNDA.atTime(15, 0));
        for (long atendimento : new long[] {antes, noInicio, depois}) {
            registrar(atendimento, "REALIZADO");
        }
        esperar(antes, 1, 10);
        esperar(noInicio, 2, 20);
        esperar(depois, 2, 20);
    }

    @Test
    void registrarDepoisDaTrocaNaoMudaAVersaoDoAtendimento() throws Exception {
        long atendimento = reserva(joana, SEGUNDA.atTime(10, 0));
        chegarEm(SEGUNDA.plusDays(1).atTime(9, 0));
        registrar(atendimento, "REALIZADO");
        esperar(atendimento, 1, 10);
    }

    @Test
    void versaoPublicadaDepoisDoAtendimentoNaoOAlcanca() throws Exception {
        long atendimento = reserva(joana, SEGUNDA.atTime(14, 0));
        chegarEm(SEGUNDA.atTime(15, 0));
        registrar(atendimento, "REALIZADO");
        publicar(centro.admin(), centro, "{\"pontosPorAtendimento\": 99}").andExpect(status().isCreated());
        esperar(atendimento, 2, 20);
    }

    @Test
    void correcaoParaFaltaZeraEVoltarARealizadoDevolveOsPontos() throws Exception {
        long atendimento = reserva(joana, SEGUNDA.atTime(14, 0));
        chegarEm(SEGUNDA.atTime(15, 0));
        registrar(atendimento, "REALIZADO");
        esperar(atendimento, 2, 20);
        corrigir(atendimento, "NAO_COMPARECEU");
        previstos(joana, atendimento)
                .andExpect(jsonPath("$.versao").value(2))
                .andExpect(jsonPath("$.motivo").value("NAO_REALIZADO"))
                .andExpect(jsonPath("$.total").value(0));
        corrigir(atendimento, "REALIZADO");
        esperar(atendimento, 2, 20);
    }

    @Test
    void versaoCanceladaAntesDeComecarDeixaAAnteriorValer() throws Exception {
        como(centro.admin(), delete(BASE + "/regras/2", estabelecimento(centro))).andExpect(status().isOk());
        long atendimento = reserva(joana, SEGUNDA.atTime(14, 0));
        chegarEm(SEGUNDA.atTime(15, 0));
        registrar(atendimento, "REALIZADO");
        esperar(atendimento, 1, 10);
    }

    @Test
    void pausaNoMeioDoDiaZeraSoOsAtendimentosDepoisDela() throws Exception {
        publicar(centro.admin(), centro, "{\"vigenteDesde\": \"2026-10-05T16:00:00Z\", \"programaAtivo\": false}")
                .andExpect(status().isCreated());
        long antes = reserva(joana, SEGUNDA.atTime(11, 0));
        long depois = reserva(joana, SEGUNDA.atTime(14, 0));
        chegarEm(SEGUNDA.atTime(15, 0));
        registrar(antes, "REALIZADO");
        registrar(depois, "REALIZADO");
        esperar(antes, 2, 20);
        previstos(joana, depois)
                .andExpect(jsonPath("$.versao").value(3))
                .andExpect(jsonPath("$.motivo").value("PROGRAMA_PAUSADO"))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void oMesmoHorarioLocalCaiEmVersoesDiferentesConformeOFusoDaFilial() throws Exception {
        // Norte em Manaus (UTC-4): 10:00 local sao 14:00Z, depois da troca das 13:30Z.
        jdbc.update("update unidade set fuso_horario = 'America/Manaus' where id = ?", norte.unidade().getId());
        publicar(norte.admin(), norte, V1).andExpect(status().isCreated());
        publicar(norte.admin(), norte, V2).andExpect(status().isCreated());
        LocalDateTime dezHoras = SEGUNDA.atTime(10, 0);
        long emSaoPaulo = reserva(joana, dezHoras);
        long emManaus = id(reservar(joana, norte, norte.ana(), dezHoras).andExpect(status().isCreated()).andReturn());

        chegarEm(SEGUNDA.atTime(15, 0));
        registrar(emSaoPaulo, "REALIZADO");
        como(norte.recepcao(), post("/api/agendamentos/{id}/comparecimento", emManaus),
                "{\"resultado\":\"REALIZADO\"}").andExpect(status().isOk());
        esperar(emSaoPaulo, 1, 10);
        previstos(joana, emManaus)
                .andExpect(jsonPath("$.inicio").value("2026-10-05T14:00:00Z"))
                .andExpect(jsonPath("$.versao").value(2))
                .andExpect(jsonPath("$.total").value(20));
    }

    void corrigir(long atendimento, String resultado) throws Exception {
        como(centro.recepcao(), patch("/api/agendamentos/{id}/comparecimento", atendimento),
                "{\"resultado\":\"" + resultado + "\", \"motivo\":\"lancado errado\"}").andExpect(status().isOk());
    }
}
