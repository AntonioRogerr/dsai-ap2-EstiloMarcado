package br.ufpa.dsai.estilomarcado.comparecimento;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Um dia de salao de ponta a ponta. Na segunda, Joana (10:00) e Maria (14:00)
 * marcaram com a Ana e Pedro (11:00) com o Bruno. Na terca de manha a equipe
 * abre a agenda, ve os pendentes de ontem e registra: a Ana marca a Joana, a
 * recepcao marca Pedro e Maria como falta em lote e depois corrige a Maria.
 * O painel do cliente, a agenda do profissional, o historico e o relatorio
 * operacional acompanham cada passo.
 */
class FluxoDeComparecimentoTest extends CenarioDeComparecimento {

    private static final String DIA = "2026-10-05";

    private Usuario pedro;
    private Usuario maria;
    private long dePedro;
    private long deMaria;

    @BeforeEach
    void segundaDoSalao() throws Exception {
        reservaDaJoanaAsDez();
        pedro = cliente("Pedro");
        maria = cliente("Maria");
        dePedro = reserva(pedro, centro, centro.bruno(), SEGUNDA.atTime(11, 0));
        deMaria = reserva(maria, centro, centro.ana(), SEGUNDA.atTime(14, 0));
        chegarEm(SEGUNDA.plusDays(1).atTime(9, 0));
    }

    @Test
    void manhaDeTercaComTudoPendente() throws Exception {
        pendentesDeOntem().andExpect(jsonPath("$.data").value(DIA)).andExpect(jsonPath("$.itens.length()").value(3));
        atrasados().andExpect(jsonPath("$.total").value(3)).andExpect(jsonPath("$.dias[0].data").value(DIA));
        painelDe(joana).andExpect(jsonPath("$.resumo.realizados").value(0))
                .andExpect(jsonPath("$.resumo.pendentesRegistro").value(1));
        relatorio().andExpect(jsonPath("$.total.pendentesRegistro").value(3))
                .andExpect(jsonPath("$.total.realizados").value(0));
    }

    @Test
    void registrosDaManhaChegamATodasAsTelas() throws Exception {
        registrar(centro.contaAna(), reserva, "REALIZADO").andExpect(status().isOk());
        loteDeFaltas(dePedro, deMaria).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));

        pendentesDeOntem().andExpect(jsonPath("$.itens.length()").value(0));
        atrasados().andExpect(jsonPath("$.total").value(0));
        painelDe(joana).andExpect(jsonPath("$.resumo.realizados").value(1))
                .andExpect(jsonPath("$.resumo.pendentesRegistro").value(0));
        painelDe(maria).andExpect(jsonPath("$.resumo.naoCompareceu").value(1))
                .andExpect(jsonPath("$.historico[0].status").value("NAO_COMPARECEU"));
        relatorio().andExpect(jsonPath("$.total.realizados").value(1))
                .andExpect(jsonPath("$.total.naoCompareceu").value(2))
                .andExpect(jsonPath("$.total.pendentesRegistro").value(0));
    }

    @Test
    void correcaoDaRecepcaoApareceNoPainelNaAgendaENoRelatorio() throws Exception {
        loteDeFaltas(dePedro, deMaria).andExpect(status().isOk());
        chegarEm(SEGUNDA.plusDays(1).atTime(10, 0));
        corrigir(centro.recepcao(), deMaria, "REALIZADO", "chegou e foi atendida pelo encaixe")
                .andExpect(status().isOk());

        painelDe(maria).andExpect(jsonPath("$.resumo.realizados").value(1))
                .andExpect(jsonPath("$.resumo.naoCompareceu").value(0));
        relatorio().andExpect(jsonPath("$.total.realizados").value(1))
                .andExpect(jsonPath("$.total.naoCompareceu").value(1))
                .andExpect(jsonPath("$.total.correcoesRegistro").value(0));
        // A correcao conta no dia em que foi feita, nao no dia do atendimento.
        relatorioDe("2026-10-06").andExpect(jsonPath("$.total.correcoesRegistro").value(1));
        como(centro.contaAna(), get("/api/painel/agenda").param("data", DIA)).andExpect(status().isOk())
                .andExpect(jsonPath("$[1].id").value(deMaria))
                .andExpect(jsonPath("$[1].status").value("REALIZADO"))
                .andExpect(jsonPath("$[1].corrigivelAte").value("2026-10-08T13:00:00Z"));
    }

    @Test
    void historicoGuardaQuemRegistrouECorrigiu() throws Exception {
        loteDeFaltas(deMaria).andExpect(status().isOk());
        corrigir(centro.contaAna(), deMaria, "REALIZADO", "estava na sala de espera").andExpect(status().isOk());
        ResultActions historico = como(centro.recepcao(), get("/api/agendamentos/{id}/comparecimento/historico", deMaria))
                .andExpect(status().isOk());
        List<String> tipos = campo(historico.andReturn(), "$[*].tipo");
        List<String> autores = campo(historico.andReturn(), "$[*].autorNome");
        assertEquals(List.of("FALTA", "CORRECAO_REGISTRO"), tipos);
        assertEquals(List.of(centro.recepcao().getNome(), centro.contaAna().getNome()), autores);
        como(centro.recepcao(), get("/api/agendamentos/{id}/eventos", deMaria)).andExpect(status().isOk())
                .andExpect(jsonPath("$[-1:].motivo").value("estava na sala de espera"));
    }

    @Test
    void prazoDaCorrecaoAcabaDoisDiasDepoisDoRegistro() throws Exception {
        loteDeFaltas(dePedro).andExpect(status().isOk());
        RELOGIO.irPara(Instant.parse("2026-10-08T12:00:00.001Z"));
        corrigir(centro.recepcao(), dePedro, "REALIZADO", "lembrou depois").andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("PRAZO_CORRECAO_ENCERRADO"));
        painelDe(pedro).andExpect(jsonPath("$.resumo.naoCompareceu").value(1));
    }

    @Test
    void loteComUmJaRegistradoNaoGravaNenhum() throws Exception {
        registrar(centro.contaAna(), deMaria, "REALIZADO").andExpect(status().isOk());
        loteDeFaltas(dePedro, deMaria).andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("COMPARECIMENTO_JA_REGISTRADO"));
        assertEquals("AGENDADO", statusGravado(dePedro));
        pendentesDeOntem().andExpect(jsonPath("$.itens.length()").value(2));
    }

    private ResultActions loteDeFaltas(long... ids) throws Exception {
        String lista = java.util.Arrays.stream(ids).mapToObj(Long::toString)
                .collect(java.util.stream.Collectors.joining(","));
        return como(centro.recepcao(), post("/api/unidades/{u}/comparecimentos", centro.unidade().getId()),
                "{\"resultado\":\"NAO_COMPARECEU\",\"atendimentoIds\":[" + lista + "]}");
    }

    private ResultActions pendentesDeOntem() throws Exception {
        return como(centro.recepcao(), get("/api/unidades/{u}/comparecimentos/pendentes/dia-anterior",
                centro.unidade().getId())).andExpect(status().isOk());
    }

    private ResultActions atrasados() throws Exception {
        return como(centro.recepcao(), get("/api/unidades/{u}/comparecimentos/pendentes/atrasados",
                centro.unidade().getId())).andExpect(status().isOk());
    }

    private ResultActions painelDe(Usuario cliente) throws Exception {
        return como(cliente, get("/api/me/painel")).andExpect(status().isOk());
    }

    private ResultActions relatorio() throws Exception {
        return relatorioDe(DIA);
    }

    private ResultActions relatorioDe(String dia) throws Exception {
        return como(centro.admin(), get("/api/unidades/{u}/relatorios/operacionais", centro.unidade().getId())
                .param("de", dia).param("ate", dia)).andExpect(status().isOk());
    }
}
