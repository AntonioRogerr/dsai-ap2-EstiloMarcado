package br.ufpa.dsai.estilomarcado.regressao;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;

/**
 * A marcacao segue a sequencia servico, profissional e horario pelas rotas
 * publicas: o cliente escolhe o servico da filial, ve quem esta habilitado,
 * consulta os horarios (de um profissional ou de qualquer um) e reserva um
 * dos horarios oferecidos.
 */
class SequenciaDeMarcacaoTest extends CenarioDeAgenda {

    private Equipe centro;
    private Servico barba;
    private Usuario joana;

    @BeforeEach
    void cenario() {
        centro = equipe("Centro");
        barba = servico(centro.unidade(), "Barba", 20, 10, centro.bruno());
        joana = cliente("Joana");
    }

    @Test
    void clienteMarcaPelasRotasPublicasNaOrdemDaJornada() throws Exception {
        MvcResult catalogo = mvc.perform(get("/api/unidades/{u}/servicos", centro.unidade().getId()))
                .andExpect(status().isOk()).andReturn();
        List<String> nomes = campo(catalogo, "$[*].nome");
        assertEquals(List.of("Barba", "Corte"), nomes.stream().sorted().toList());

        List<Integer> habilitados = campo(catalogo, "$[?(@.nome=='Barba')].profissionais[*].id");
        assertEquals(List.of(centro.bruno().getId().intValue()), habilitados);
        mvc.perform(get("/api/unidades/{u}/profissionais/{p}", centro.unidade().getId(), centro.bruno().getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Bruno Centro"));

        List<String> inicios = campo(horarios(centro, barba, SEGUNDA, centro.bruno()).andExpect(status().isOk())
                .andReturn(), "$.horarios[*].inicio");
        String escolhido = inicios.get(2);
        assertEquals("2026-10-05T09:30:00", escolhido);
        reservar(joana, centro, barba, centro.bruno(), LocalDateTime.parse(escolhido), UUID.randomUUID())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.servicoNome").value("Barba"))
                .andExpect(jsonPath("$.profissionalId").value(centro.bruno().getId()))
                .andExpect(jsonPath("$.fim").value("2026-10-05T09:50:00"));

        List<String> depois = inicios(centro, barba, SEGUNDA, centro.bruno());
        assertFalse(depois.contains(escolhido));
        assertFalse(depois.contains("2026-10-05T09:45:00"), "intervalo de 10 min apos a barba: " + depois);
        assertTrue(depois.contains("2026-10-05T10:00:00"), depois.toString());
    }

    @Test
    void consultaSemProfissionalOfereceQualquerUmLivre() throws Exception {
        reservar(joana, centro, centro.ana(), SEGUNDA.atTime(10, 0)).andExpect(status().isCreated());
        List<Integer> naqueleHorario = campo(horarios(centro, centro.corte(), SEGUNDA, null).andReturn(),
                "$.horarios[?(@.inicio=='2026-10-05T10:00:00')].profissionalId");
        assertEquals(List.of(centro.bruno().getId().intValue()), naqueleHorario);
        reservar(cliente("Pedro"), centro, centro.bruno(), SEGUNDA.atTime(10, 0)).andExpect(status().isCreated());
        List<Integer> esgotado = campo(horarios(centro, centro.corte(), SEGUNDA, null).andReturn(),
                "$.horarios[?(@.inicio=='2026-10-05T10:00:00')].profissionalId");
        assertEquals(List.of(), esgotado);
    }

    @Test
    void profissionalNaoHabilitadoNaoApareceNemReserva() throws Exception {
        List<Integer> profissionais = campo(horarios(centro, barba, SEGUNDA, null).andReturn(),
                "$.horarios[*].profissionalId");
        assertTrue(profissionais.stream().allMatch(id -> id == centro.bruno().getId().intValue()));
        horarios(centro, barba, SEGUNDA, centro.ana()).andExpect(status().isNotFound());
        reservar(joana, centro, barba, centro.ana(), SEGUNDA.atTime(9, 0), UUID.randomUUID())
                .andExpect(status().isNotFound());
    }

    @Test
    void profissionalInativoSaiDaSequencia() throws Exception {
        jdbc.update("update profissional set ativo=false where id=?", centro.bruno().getId());
        List<String> nomes = campo(mvc.perform(get("/api/unidades/{u}/servicos", centro.unidade().getId()))
                .andReturn(), "$[*].nome");
        assertEquals(List.of("Corte"), nomes, "barba fica sem profissional ativo");
        horarios(centro, centro.corte(), SEGUNDA, centro.bruno()).andExpect(status().isNotFound());
        reservar(joana, centro, centro.bruno(), SEGUNDA.atTime(9, 0)).andExpect(status().isNotFound());
        reservar(joana, centro, centro.ana(), SEGUNDA.atTime(9, 0)).andExpect(status().isCreated());
    }

    @Test
    void servicoEProfissionalPrecisamSerDaFilialDaReserva() throws Exception {
        Equipe norte = equipe("Norte");
        reservar(joana, centro, centro.corte(), norte.ana(), SEGUNDA.atTime(9, 0), UUID.randomUUID())
                .andExpect(status().isNotFound());
        reservar(joana, centro, norte.corte(), norte.ana(), SEGUNDA.atTime(9, 0), UUID.randomUUID())
                .andExpect(status().isNotFound());
        horarios(centro, norte.corte(), SEGUNDA, null).andExpect(status().isNotFound());
        assertEquals(0, contar("select count(*) from atendimento"));
    }

    @Test
    void detalhePublicoSoMostraProfissionalAtivoDaPropriaFilial() throws Exception {
        String rota = "/api/unidades/{u}/profissionais/{p}";
        Equipe norte = equipe("Norte");
        mvc.perform(get(rota, centro.unidade().getId(), norte.ana().getId())).andExpect(status().isNotFound());
        jdbc.update("update profissional set ativo=false where id=?", centro.ana().getId());
        mvc.perform(get(rota, centro.unidade().getId(), centro.ana().getId())).andExpect(status().isNotFound());
        List<String> equipe = campo(mvc.perform(get("/api/unidades/{u}/profissionais", centro.unidade().getId()))
                .andReturn(), "$[*].nome");
        assertEquals(List.of("Bruno Centro"), equipe);
    }

    @Test
    void filialInativaInterrompeASequencia() throws Exception {
        jdbc.update("update unidade set ativa=false where id=?", centro.unidade().getId());
        horarios(centro, centro.corte(), SEGUNDA, null).andExpect(status().isNotFound());
        reservar(joana, centro, centro.ana(), SEGUNDA.atTime(9, 0)).andExpect(status().isNotFound());
    }
}
