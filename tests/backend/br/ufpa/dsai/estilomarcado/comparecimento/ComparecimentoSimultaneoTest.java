package br.ufpa.dsai.estilomarcado.comparecimento;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.regressao.Largada;

/**
 * Pedidos de registro e correcao que chegam juntos: a trava do atendimento
 * deixa um vencer e os outros veem o estado ja gravado.
 */
class ComparecimentoSimultaneoTest extends CenarioDeComparecimento {

    private static final LocalDateTime DEZ_HORAS = SEGUNDA.atTime(10, 0);

    private Equipe centro;
    private long reserva;

    @BeforeEach
    void reservar() throws Exception {
        centro = equipe("Centro");
        reserva = reserva(cliente("Joana"), centro, centro.ana(), DEZ_HORAS);
        chegarEm(DEZ_HORAS.plusMinutes(15));
    }

    @RepeatedTest(3)
    void resultadosDiferentesAoMesmoTempoUmVenceEOOutroRecebe409() throws Exception {
        Usuario[] autores = {centro.recepcao(), centro.contaAna()};
        String[] resultados = {"REALIZADO", "NAO_COMPARECEU"};
        List<MvcResult> respostas = Largada.disputar(2,
                i -> registrar(autores[i], reserva, resultados[i]).andReturn());
        int vencedor = indiceDoUnico(respostas, 200);
        int perdedor = 1 - vencedor;
        assertEquals(409, respostas.get(perdedor).getResponse().getStatus());
        assertEquals("COMPARECIMENTO_JA_REGISTRADO", campo(respostas.get(perdedor), "$.codigo"));
        assertEquals(resultados[vencedor], statusGravado(reserva));
        assertEquals(autores[vencedor].getId(), jdbc.queryForObject(
                "select registrado_por from atendimento where id=?", Long.class, reserva));
        assertEquals(1, eventos(reserva, "COMPARECIMENTO") + eventos(reserva, "FALTA"));
    }

    @Test
    void oitoRegistrosIguaisAoMesmoTempoGravamUmEventoSo() throws Exception {
        List<MvcResult> respostas = Largada.disputar(8,
                i -> registrar(i % 2 == 0 ? centro.recepcao() : centro.admin(), reserva, "REALIZADO").andReturn());
        for (MvcResult resposta : respostas) {
            assertEquals(200, resposta.getResponse().getStatus());
            assertEquals("REALIZADO", campo(resposta, "$.status"));
        }
        assertEquals(1, eventos(reserva, "COMPARECIMENTO"));
        assertEquals(1, contar("select count(distinct registrado_em) from atendimento where id=?", reserva));
    }

    @RepeatedTest(3)
    void duasCorrecoesIguaisAoMesmoTempoAplicamUmaVez() throws Exception {
        registrar(centro.recepcao(), reserva, "REALIZADO").andReturn();
        List<MvcResult> respostas = Largada.disputar(2,
                i -> corrigir(centro.recepcao(), reserva, "NAO_COMPARECEU", "correcao " + i).andReturn());
        int perdedor = 1 - indiceDoUnico(respostas, 200);
        assertEquals("COMPARECIMENTO_SEM_MUDANCA", campo(respostas.get(perdedor), "$.codigo"));
        assertEquals("NAO_COMPARECEU", statusGravado(reserva));
        assertEquals(1, eventos(reserva, "CORRECAO_REGISTRO"));
    }

    @Test
    void registroECorrecaoAoMesmoTempoTerminamNumEstadoCoerente() throws Exception {
        List<MvcResult> respostas = Largada.disputar(2, i -> i == 0
                ? registrar(centro.recepcao(), reserva, "NAO_COMPARECEU").andReturn()
                : corrigir(centro.admin(), reserva, "REALIZADO", "chegou atrasada").andReturn());
        assertEquals(200, respostas.get(0).getResponse().getStatus());
        int correcao = respostas.get(1).getResponse().getStatus();
        if (correcao == 200) {
            assertEquals("REALIZADO", statusGravado(reserva));
            assertEquals(1, eventos(reserva, "CORRECAO_REGISTRO"));
        } else {
            assertEquals(409, correcao);
            assertEquals("COMPARECIMENTO_NAO_REGISTRADO", campo(respostas.get(1), "$.codigo"));
            assertEquals("NAO_COMPARECEU", statusGravado(reserva));
            assertEquals(0, eventos(reserva, "CORRECAO_REGISTRO"));
        }
        assertEquals(1, eventos(reserva, "FALTA"));
    }

    @RepeatedTest(3)
    void registroNaoAbreEspacoParaReservaSobrepostaFeitaAoMesmoTempo() throws Exception {
        Usuario pedro = cliente("Pedro");
        chegarEm(DEZ_HORAS.plusMinutes(5));
        List<MvcResult> respostas = Largada.disputar(2, i -> i == 0
                ? registrar(centro.recepcao(), reserva, "NAO_COMPARECEU").andReturn()
                : reservar(pedro, centro, centro.ana(), DEZ_HORAS.plusMinutes(15)).andReturn());
        assertEquals(200, respostas.get(0).getResponse().getStatus());
        assertEquals(409, respostas.get(1).getResponse().getStatus());
        assertEquals("HORARIO_INDISPONIVEL", campo(respostas.get(1), "$.codigo"));
        assertEquals(1, contar("select count(*) from atendimento where profissional_id=?", centro.ana().getId()));
    }

    private static int indiceDoUnico(List<MvcResult> respostas, int status) {
        int indice = -1;
        for (int i = 0; i < respostas.size(); i++) {
            if (respostas.get(i).getResponse().getStatus() == status) {
                assertEquals(-1, indice, "mais de uma resposta " + status);
                indice = i;
            }
        }
        assertNotEquals(-1, indice, "nenhuma resposta " + status);
        return indice;
    }
}
