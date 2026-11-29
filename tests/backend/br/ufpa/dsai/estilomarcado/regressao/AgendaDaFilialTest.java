package br.ufpa.dsai.estilomarcado.regressao;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Agenda da filial vista pela recepcao e agenda do cliente: filtros por
 * periodo, situacao e profissional, limite de 31 dias e paginacao de ate 100
 * itens.
 */
class AgendaDaFilialTest extends CenarioDeAgenda {

    private Equipe centro;
    private Usuario joana;

    @BeforeEach
    void agendaDaSemana() throws Exception {
        centro = equipe("Centro");
        joana = cliente("Joana");
        Usuario pedro = cliente("Pedro");
        reservar(joana, centro, centro.ana(), SEGUNDA.atTime(9, 0)).andExpect(status().isCreated());
        reservar(pedro, centro, centro.bruno(), SEGUNDA.atTime(9, 0)).andExpect(status().isCreated());
        long cancelada = id(reservar(joana, centro, centro.ana(), SEGUNDA.plusDays(1).atTime(14, 0))
                .andExpect(status().isCreated()).andReturn());
        como(joana, post("/api/agendamentos/{id}/cancelamentos", cancelada)).andExpect(status().isOk());
        long confirmada = id(reservar(pedro, centro, centro.ana(), SEGUNDA.plusDays(8).atTime(10, 0))
                .andExpect(status().isCreated()).andReturn());
        como(centro.recepcao(), post("/api/agendamentos/{id}/confirmacoes", confirmada)).andExpect(status().isOk());
    }

    @ParameterizedTest(name = "filtro {0} devolve {1} itens")
    @CsvSource(delimiter = ';', value = {
            "de=2026-10-01&ate=2026-10-31; 4",
            "de=2026-10-05&ate=2026-10-05; 2",
            "de=2026-10-06&ate=2026-10-12; 1",
            "de=2026-10-01&ate=2026-10-31&status=CANCELADO; 1",
            "de=2026-10-01&ate=2026-10-31&status=CONFIRMADO; 1",
            "de=2026-10-01&ate=2026-10-31&status=AGENDADO; 2",
            "de=2026-10-07&ate=2026-10-12; 0",
            "de=2026-10-01&ate=2026-10-31&tamanho=1; 1",
            "de=2026-10-01&ate=2026-10-31&tamanho=3&pagina=1; 1",
            "de=2026-10-01&ate=2026-10-31&tamanho=100; 4"
    })
    void filtrosDaAgendaDaFilial(String filtro, int esperado) throws Exception {
        List<Object> itens = campo(como(centro.recepcao(), get("/api/unidades/{u}/agendamentos?" + filtro,
                centro.unidade().getId())).andExpect(status().isOk()).andReturn(), "$");
        assertEquals(esperado, itens.size());
    }

    @Test
    void agendaVemEmOrdemDeInicioComAsCondicoesAcordadas() throws Exception {
        var resultado = como(centro.recepcao(), get("/api/unidades/{u}/agendamentos?de=2026-10-01&ate=2026-10-31",
                centro.unidade().getId())).andReturn();
        List<String> inicios = campo(resultado, "$[*].inicio");
        assertEquals(inicios.stream().sorted().toList(), inicios);
        assertEquals("2026-10-05T09:00:00", inicios.getFirst());
        List<String> servicos = campo(resultado, "$[*].servicoNome");
        List<Double> precos = campo(resultado, "$[*].precoAcordado");
        assertEquals(List.of("Corte", "Corte", "Corte", "Corte"), servicos);
        assertEquals(List.of(50.0, 50.0, 50.0, 50.0), precos);
    }

    @Test
    void filtroPorProfissionalSeparaAAgendaDeCadaUm() throws Exception {
        String periodo = "/api/unidades/{u}/agendamentos?de=2026-10-01&ate=2026-10-31&profissionalId=";
        List<Integer> daAna = campo(como(centro.admin(), get(periodo + centro.ana().getId(),
                centro.unidade().getId())).andReturn(), "$[*].profissionalId");
        List<Integer> doBruno = campo(como(centro.admin(), get(periodo + centro.bruno().getId(),
                centro.unidade().getId())).andReturn(), "$[*].profissionalId");
        assertEquals(3, daAna.size());
        assertEquals(List.of(centro.bruno().getId().intValue()), doBruno);
    }

    @ParameterizedTest(name = "consulta {0} responde 400")
    @CsvSource(delimiter = ';', value = {
            "de=2026-10-01&ate=2026-11-01",
            "de=2026-10-10&ate=2026-10-09",
            "de=2026-10-01&ate=2026-10-31&tamanho=0",
            "de=2026-10-01&ate=2026-10-31&tamanho=101",
            "de=2026-10-01&ate=2026-10-31&pagina=-1"
    })
    void periodoEPaginaForaDoLimite(String filtro) throws Exception {
        como(centro.recepcao(), get("/api/unidades/{u}/agendamentos?" + filtro, centro.unidade().getId()))
                .andExpect(status().isBadRequest());
        como(joana, get("/api/me/agendamentos?" + filtro)).andExpect(status().isBadRequest());
    }

    @Test
    void agendaDoClienteMostraSoAsReservasDele() throws Exception {
        List<String> situacoes = campo(como(joana, get("/api/me/agendamentos?de=2026-10-01&ate=2026-10-31"))
                .andReturn(), "$[*].status");
        assertEquals(List.of("AGENDADO", "CANCELADO"), situacoes.stream().sorted().toList());
        List<Object> soAgendadas = campo(como(joana, get("/api/me/agendamentos?de=2026-10-01&ate=2026-10-31"
                + "&status=AGENDADO")).andReturn(), "$");
        assertEquals(1, soAgendadas.size());
        List<Object> deOutroServico = campo(como(joana, get("/api/me/agendamentos?de=2026-10-01&ate=2026-10-31"
                + "&servicoId=" + (centro.corte().getId() + 999))).andReturn(), "$");
        assertEquals(List.of(), deOutroServico);
    }

    @Test
    void clientesDaFilialSaoOsQueJaReservaramNela() throws Exception {
        List<String> nomes = campo(como(centro.recepcao(), get("/api/unidades/{u}/clientes",
                centro.unidade().getId())).andReturn(), "$[*].nome");
        assertEquals(List.of("Joana", "Pedro"), nomes.stream().sorted().toList());
        Equipe norte = equipe("Norte");
        assertEquals(List.of(), campo(como(norte.recepcao(), get("/api/unidades/{u}/clientes",
                norte.unidade().getId())).andReturn(), "$"));
    }
}
