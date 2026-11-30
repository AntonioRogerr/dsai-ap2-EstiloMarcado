package br.ufpa.dsai.estilomarcado.comparecimento;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Resumo do painel do cliente com o comparecimento registrado. Joana reservou
 * com a Ana na segunda as 09:00, 10:00, 11:00 e 15:00, e ainda tem um horario
 * na terca. As 15:00 foi cancelada. Ao meio-dia de segunda a recepcao marca
 * as 09:00 como realizada e as 10:00 como falta; as 11:00 fica sem registro.
 *
 * <p>Antes, o painel contava como realizado todo atendimento passado nao
 * cancelado: aqui daria 3 realizados (09:00, 10:00 e 11:00).
 */
class ResumoDoPainelDoClienteTest extends CenarioDeComparecimento {

    private long nove;
    private long dez;
    private long onze;
    private long terca;

    @BeforeEach
    void segundaDaJoana() throws Exception {
        centro = equipe("Centro");
        joana = cliente("Joana");
        nove = reserva(joana, centro, centro.ana(), SEGUNDA.atTime(9, 0));
        dez = reserva(joana, centro, centro.ana(), DEZ_HORAS);
        onze = reserva(joana, centro, centro.ana(), SEGUNDA.atTime(11, 0));
        long quinze = reserva(joana, centro, centro.ana(), SEGUNDA.atTime(15, 0));
        terca = reserva(joana, centro, centro.ana(), SEGUNDA.plusDays(1).atTime(9, 0));
        como(joana, post("/api/agendamentos/{id}/cancelamentos", quinze)).andExpect(status().isOk());
        chegarEm(SEGUNDA.atTime(12, 0));
    }

    @Test
    void semRegistroNadaContaComoRealizado() throws Exception {
        painel().andExpect(jsonPath("$.resumo.realizados").value(0))
                .andExpect(jsonPath("$.resumo.naoCompareceu").value(0))
                .andExpect(jsonPath("$.resumo.pendentesRegistro").value(3))
                .andExpect(jsonPath("$.resumo.cancelados").value(1))
                .andExpect(jsonPath("$.resumo.proximosAtivos").value(1));
    }

    @Test
    void realizadoContaSoOQueFoiRegistradoComoRealizado() throws Exception {
        registrar(centro.recepcao(), nove, "REALIZADO").andExpect(status().isOk());
        registrar(centro.recepcao(), dez, "NAO_COMPARECEU").andExpect(status().isOk());
        painel().andExpect(jsonPath("$.resumo.realizados").value(1))
                .andExpect(jsonPath("$.resumo.naoCompareceu").value(1))
                .andExpect(jsonPath("$.resumo.pendentesRegistro").value(1))
                .andExpect(jsonPath("$.resumo.cancelados").value(1))
                .andExpect(jsonPath("$.resumo.proximosAtivos").value(1));
    }

    @Test
    void correcaoDeFaltaParaRealizadoMudaAsContagens() throws Exception {
        registrar(centro.recepcao(), dez, "NAO_COMPARECEU").andExpect(status().isOk());
        corrigir(centro.recepcao(), dez, "REALIZADO", "cliente chegou atrasado")
                .andExpect(status().isOk());
        painel().andExpect(jsonPath("$.resumo.realizados").value(1))
                .andExpect(jsonPath("$.resumo.naoCompareceu").value(0))
                .andExpect(jsonPath("$.resumo.pendentesRegistro").value(2));
    }

    @Test
    void historicoMostraASituacaoDeCadaAtendimento() throws Exception {
        registrar(centro.contaAna(), nove, "REALIZADO").andExpect(status().isOk());
        registrar(centro.contaAna(), dez, "NAO_COMPARECEU").andExpect(status().isOk());
        painel().andExpect(jsonPath("$.proximo.id").value(terca))
                .andExpect(jsonPath("$.historico.length()").value(4))
                .andExpect(jsonPath("$.historico[1].id").value(onze))
                .andExpect(jsonPath("$.historico[1].status").value("AGENDADO"))
                .andExpect(jsonPath("$.historico[1].pendenteRegistro").value(true))
                .andExpect(jsonPath("$.historico[2].id").value(dez))
                .andExpect(jsonPath("$.historico[2].status").value("NAO_COMPARECEU"))
                .andExpect(jsonPath("$.historico[2].pendenteRegistro").value(false))
                .andExpect(jsonPath("$.historico[3].id").value(nove))
                .andExpect(jsonPath("$.historico[3].status").value("REALIZADO"));
    }

    @Test
    void reservaQueAindaNaoComecouNaoFicaPendente() throws Exception {
        chegarEm(SEGUNDA.atTime(10, 59));
        painel().andExpect(jsonPath("$.resumo.pendentesRegistro").value(2))
                .andExpect(jsonPath("$.resumo.proximosAtivos").value(2));
    }

    private ResultActions painel() throws Exception {
        return como(joana, get("/api/me/painel")).andExpect(status().isOk());
    }
}
