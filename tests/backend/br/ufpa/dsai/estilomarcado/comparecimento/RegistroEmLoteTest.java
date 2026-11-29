package br.ufpa.dsai.estilomarcado.comparecimento;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.regressao.Largada;

/**
 * Registro em lote pela recepcao. Agenda do Centro na segunda: Ana 10:00,
 * Bruno 10:00, Ana 10:30 e Ana 14:00. O relogio fica em 11:00.
 */
class RegistroEmLoteTest extends CenarioDeComparecimento {

    private Equipe centro;
    private long anaDez;
    private long brunoDez;
    private long anaDezEMeia;
    private long tarde;

    @BeforeEach
    void montarAgenda() throws Exception {
        centro = equipe("Centro");
        anaDezEMeia = reserva(cliente("Rita"), centro, centro.ana(), SEGUNDA.atTime(10, 30));
        brunoDez = reserva(cliente("Pedro"), centro, centro.bruno(), SEGUNDA.atTime(10, 0));
        anaDez = reserva(cliente("Joana"), centro, centro.ana(), SEGUNDA.atTime(10, 0));
        tarde = reserva(cliente("Maria"), centro, centro.ana(), SEGUNDA.atTime(14, 0));
        chegarEm(SEGUNDA.atTime(11, 0));
    }

    @Test
    void registraTodosEDevolveEmOrdemDeInicio() throws Exception {
        lote(centro.recepcao(), "REALIZADO", "atendimentos da manha", anaDezEMeia, brunoDez, anaDez)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].id").value(brunoDez))
                .andExpect(jsonPath("$[1].id").value(anaDez))
                .andExpect(jsonPath("$[2].id").value(anaDezEMeia))
                .andExpect(jsonPath("$[*].status", Matchers.everyItem(Matchers.is("REALIZADO"))))
                .andExpect(jsonPath("$[*].observacao", Matchers.everyItem(Matchers.is("atendimentos da manha"))));
        for (long id : new long[] {anaDez, brunoDez, anaDezEMeia}) {
            assertEquals("REALIZADO", statusGravado(id));
            assertEquals(1, eventos(id, "COMPARECIMENTO"));
        }
        assertEquals("AGENDADO", statusGravado(tarde));
    }

    @Test
    void itemQueAindaNaoComecouDesfazOLoteInteiro() throws Exception {
        lote(centro.recepcao(), "NAO_COMPARECEU", null, anaDez, tarde, brunoDez)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AGENDAMENTO_NAO_INICIADO"))
                .andExpect(jsonPath("$.mensagem", Matchers.containsString("atendimento " + tarde)));
        nadaRegistrado();
    }

    @Test
    void itemComOutroResultadoDesfazOLoteInteiro() throws Exception {
        registrar(centro.recepcao(), brunoDez, "NAO_COMPARECEU").andExpect(status().isOk());
        lote(centro.recepcao(), "REALIZADO", null, anaDez, brunoDez)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("COMPARECIMENTO_JA_REGISTRADO"));
        assertEquals("AGENDADO", statusGravado(anaDez));
        assertEquals("NAO_COMPARECEU", statusGravado(brunoDez));
    }

    @Test
    void itemComOMesmoResultadoJaGravadoNaoGeraOutroEvento() throws Exception {
        registrar(centro.contaAna(), anaDez, "REALIZADO").andExpect(status().isOk());
        lote(centro.recepcao(), "REALIZADO", null, anaDez, brunoDez).andExpect(status().isOk());
        assertEquals(1, eventos(anaDez, "COMPARECIMENTO"));
        assertEquals(1, eventos(brunoDez, "COMPARECIMENTO"));
        assertEquals(centro.contaAna().getId(), jdbc.queryForObject(
                "select registrado_por from atendimento where id=?", Long.class, anaDez));
    }

    @Test
    void idRepetidoContaUmaVez() throws Exception {
        lote(centro.recepcao(), "REALIZADO", null, anaDez, anaDez, anaDez)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        assertEquals(1, eventos(anaDez, "COMPARECIMENTO"));
    }

    @Test
    void atendimentoDeOutraFilialOuInexistenteResponde404SemGravarNada() throws Exception {
        RELOGIO.reiniciar();
        Equipe norte = equipe("Norte");
        long doNorte = reserva(cliente("Lia"), norte, norte.ana(), SEGUNDA.atTime(10, 0));
        chegarEm(SEGUNDA.atTime(11, 0));
        lote(centro.recepcao(), "REALIZADO", null, anaDez, doNorte)
                .andExpect(status().isNotFound());
        lote(centro.recepcao(), "REALIZADO", null, anaDez, tarde + 1000)
                .andExpect(status().isNotFound());
        nadaRegistrado();
        assertEquals("AGENDADO", statusGravado(doNorte));
    }

    @Test
    void recusaLoteVazioGrandeDemaisOuSemResultado() throws Exception {
        lote(centro.recepcao(), "REALIZADO", null).andExpect(status().isBadRequest());
        long[] muitos = LongStream.rangeClosed(1, 101).toArray();
        lote(centro.recepcao(), "REALIZADO", null, muitos).andExpect(status().isBadRequest());
        lote(centro.recepcao(), "CANCELADO", null, anaDez).andExpect(status().isBadRequest());
        como(centro.recepcao(), post("/api/unidades/{u}/comparecimentos", centro.unidade().getId()),
                "{\"resultado\":\"REALIZADO\",\"atendimentoIds\":[" + anaDez + ",null]}")
                .andExpect(status().isBadRequest());
        como(centro.recepcao(), post("/api/unidades/{u}/comparecimentos", centro.unidade().getId()),
                "{\"resultado\":\"REALIZADO\"}").andExpect(status().isBadRequest());
        nadaRegistrado();
    }

    @Test
    void soRecepcaoEAdministradorDaFilialRegistramEmLote() throws Exception {
        lote(centro.contaAna(), "REALIZADO", null, anaDez).andExpect(status().isForbidden());
        lote(cliente("Outra"), "REALIZADO", null, anaDez).andExpect(status().isForbidden());
        Equipe norte = equipe("Norte");
        lote(norte.recepcao(), "REALIZADO", null, anaDez).andExpect(status().isNotFound());
        lote(norte.admin(), "REALIZADO", null, anaDez).andExpect(status().isNotFound());
        nadaRegistrado();
        lote(centro.admin(), "REALIZADO", null, anaDez).andExpect(status().isOk());
    }

    @RepeatedTest(3)
    void lotesSimultaneosEmOrdemInversaNaoTravamEntreSi() throws Exception {
        List<Long> ids = new java.util.ArrayList<>(List.of(anaDez, brunoDez, anaDezEMeia));
        List<Long> invertidos = new java.util.ArrayList<>(ids);
        Collections.reverse(invertidos);
        List<MvcResult> respostas = Largada.disputar(2, i -> lote(i == 0 ? centro.recepcao() : centro.admin(),
                "NAO_COMPARECEU", null, (i == 0 ? ids : invertidos).stream().mapToLong(Long::longValue).toArray())
                .andReturn());
        for (MvcResult resposta : respostas) {
            assertEquals(200, resposta.getResponse().getStatus());
        }
        for (long id : ids) {
            assertEquals("NAO_COMPARECEU", statusGravado(id));
            assertEquals(1, eventos(id, "FALTA"));
        }
    }

    private void nadaRegistrado() {
        assertEquals(0, contar("select count(*) from atendimento where status in ('REALIZADO','NAO_COMPARECEU')"));
        assertEquals(0, contar("select count(*) from agendamento_evento where tipo in ('COMPARECIMENTO','FALTA')"));
    }

    private ResultActions lote(Usuario quem, String resultado, String observacao, long... ids) throws Exception {
        String lista = LongStream.of(ids).mapToObj(Long::toString).collect(Collectors.joining(","));
        String extra = observacao == null ? "" : ",\"observacao\":\"" + observacao + "\"";
        return como(quem, post("/api/unidades/{u}/comparecimentos", centro.unidade().getId()),
                "{\"resultado\":\"" + resultado + "\",\"atendimentoIds\":[" + lista + "]" + extra + "}");
    }
}
