package br.ufpa.dsai.estilomarcado.regressao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import br.ufpa.dsai.estilomarcado.autenticacao.model.PerfilUsuario;
import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;

/**
 * Agenda do profissional no painel: so os atendimentos dele, em ordem de
 * horario, com o servico e a duracao acordados, por dia ou por intervalo de
 * ate 42 dias, e apenas enquanto profissional e filial estao ativos.
 */
class PainelDoProfissionalTest extends CenarioDeAgenda {

    private static final String AGENDA = "/api/painel/agenda";

    private Equipe centro;
    private Usuario joana;

    @BeforeEach
    void semanaDaAna() throws Exception {
        centro = equipe("Centro");
        joana = cliente("Joana");
        Servico escova = servico(centro.unidade(), "Escova", 50, 10, centro.ana());
        reservar(joana, centro, centro.ana(), SEGUNDA.atTime(15, 0)).andExpect(status().isCreated());
        reservar(cliente("Pedro"), centro, escova, centro.ana(), SEGUNDA.atTime(9, 0), UUID.randomUUID())
                .andExpect(status().isCreated());
        reservar(cliente("Rita"), centro, centro.bruno(), SEGUNDA.atTime(9, 0)).andExpect(status().isCreated());
        long cancelada = id(reservar(joana, centro, centro.ana(), SEGUNDA.atTime(11, 0))
                .andExpect(status().isCreated()).andReturn());
        como(joana, post("/api/agendamentos/{id}/cancelamentos", cancelada)).andExpect(status().isOk());
        reservar(joana, centro, centro.ana(), SEGUNDA.plusDays(3).atTime(16, 0)).andExpect(status().isCreated());
    }

    @Test
    void agendaDoDiaTemSoOsAtendimentosDaSessaoEmOrdem() throws Exception {
        var resultado = como(centro.contaAna(), get(AGENDA).param("data", SEGUNDA.toString()))
                .andExpect(status().isOk()).andReturn();
        List<String> inicios = campo(resultado, "$[*].inicio");
        List<String> servicos = campo(resultado, "$[*].servico");
        List<String> fins = campo(resultado, "$[*].fim");
        assertEquals(List.of("2026-10-05T09:00:00", "2026-10-05T11:00:00", "2026-10-05T15:00:00"), inicios);
        assertEquals(List.of("Escova", "Corte", "Corte"), servicos);
        assertEquals(List.of("2026-10-05T09:50:00", "2026-10-05T11:30:00", "2026-10-05T15:30:00"), fins);
        List<String> situacoes = campo(resultado, "$[*].status");
        assertEquals(List.of("AGENDADO", "CANCELADO", "AGENDADO"), situacoes);
    }

    @Test
    void painelUsaADuracaoAcordadaMesmoDepoisDeMudarOCatalogo() throws Exception {
        como(centro.admin(), put("/api/servicos/{id}", centro.corte().getId()),
                "{\"nome\":\"Corte novo\",\"duracaoMinutos\":60,\"preco\":70.00,\"profissionalIds\":["
                        + centro.ana().getId() + "," + centro.bruno().getId() + "]}").andExpect(status().isOk());
        var resultado = como(centro.contaAna(), get(AGENDA).param("data", SEGUNDA.toString())).andReturn();
        assertEquals(List.of("2026-10-05T09:50:00", "2026-10-05T11:30:00", "2026-10-05T15:30:00"),
                campo(resultado, "$[*].fim"));
    }

    @ParameterizedTest(name = "intervalo {0} a {1} traz {2} atendimentos")
    @CsvSource({"2026-10-05, 2026-10-08, 4", "2026-10-06, 2026-10-08, 1", "2026-10-01, 2026-11-11, 4",
            "2026-10-09, 2026-10-09, 0"})
    void agendaPorIntervalo(String de, String ate, int esperado) throws Exception {
        List<Object> itens = campo(como(centro.contaAna(), get(AGENDA).param("de", de).param("ate", ate))
                .andExpect(status().isOk()).andReturn(), "$");
        assertEquals(esperado, itens.size());
    }

    @ParameterizedTest(name = "intervalo {0} a {1} e recusado")
    @CsvSource({"2026-10-01, 2026-11-12", "2026-10-08, 2026-10-05"})
    void intervaloAcimaDe42DiasOuInvertidoERecusado(String de, String ate) throws Exception {
        como(centro.contaAna(), get(AGENDA).param("de", de).param("ate", ate)).andExpect(status().isBadRequest());
    }

    @Test
    void agendaDoColegaNaoApareceNoPainel() throws Exception {
        List<String> doBruno = campo(como(conta(PerfilUsuario.PROFISSIONAL, centro.unidade(),
                centro.bruno()), get(AGENDA).param("data", SEGUNDA.toString())).andReturn(),
                "$[*].inicio");
        assertEquals(List.of("2026-10-05T09:00:00"), doBruno);
    }

    @Test
    void profissionalOuFilialInativosPerdemOPainel() throws Exception {
        jdbc.update("update profissional set ativo=false where id=?", centro.ana().getId());
        como(centro.contaAna(), get(AGENDA).param("data", SEGUNDA.toString())).andExpect(status().isForbidden());
        jdbc.update("update profissional set ativo=true where id=?", centro.ana().getId());
        jdbc.update("update unidade set ativa=false where id=?", centro.unidade().getId());
        como(centro.contaAna(), get(AGENDA).param("data", SEGUNDA.toString())).andExpect(status().isForbidden());
    }
}
