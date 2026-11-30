package br.ufpa.dsai.estilomarcado.disponibilidade;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;

import br.ufpa.dsai.estilomarcado.agendamento.PreReservaOcupacao;
import br.ufpa.dsai.estilomarcado.agendamento.model.Atendimento;
import br.ufpa.dsai.estilomarcado.agendamento.repository.AtendimentoRepository;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RecursoNaoEncontradoException;
import br.ufpa.dsai.estilomarcado.catalogo.model.*;
import br.ufpa.dsai.estilomarcado.catalogo.repository.*;
import br.ufpa.dsai.estilomarcado.disponibilidade.api.dto.*;
import br.ufpa.dsai.estilomarcado.disponibilidade.service.*;
import br.ufpa.dsai.estilomarcado.disponibilidade.service.CalculadoraHorarios.Ocupacao;

/**
 * Caracteriza o {@link MotorDisponibilidadeService}: horizonte de hoje ate
 * hoje + 60 dias no fuso da filial, elegibilidade de servico e profissional,
 * ordenacao do resultado e ocupacoes de atendimentos e pre-reservas.
 */
class HorizonteDoMotorTest {

    /** 07:00 de terca, 06/10/2026, em Belem (UTC-3). */
    private static final Instant MANHA = Instant.parse("2026-10-06T10:00:00Z");
    private static final LocalDate HOJE = LocalDate.of(2026, 10, 6);

    private final UnidadeRepository unidades = mock(UnidadeRepository.class);
    private final ServicoRepository servicos = mock(ServicoRepository.class);
    private final AtendimentoRepository atendimentos = mock(AtendimentoRepository.class);
    private final PreReservaOcupacao preReservas = mock(PreReservaOcupacao.class);

    private RegrasEmMemoria regras;
    private Unidade filial;
    private Profissional ana;
    private Profissional bruno;
    private Profissional carla;
    private Servico corte;

    @BeforeEach
    void cenario() {
        regras = new RegrasEmMemoria();
        filial = regras.unidade;
        filial.setFusoHorario("America/Belem");
        ana = regras.profissional("Ana");
        bruno = regras.profissional("Bruno");
        carla = regras.profissional("Carla");
        for (int dia = 1; dia <= 7; dia++) {
            regras.jornada(ana, dia, "09:00", "12:00").jornada(bruno, dia, "09:00", "12:00")
                    .jornada(carla, dia, "09:00", "12:00");
        }
        corte = new Servico(filial, "Corte", 30, new BigDecimal("40.00"));
        ReflectionTestUtils.setField(corte, "id", 500L);
        corte.substituirProfissionais(Set.of(ana, bruno));

        when(unidades.findById(filial.getId())).thenReturn(Optional.of(filial));
        when(servicos.findById(corte.getId())).thenReturn(Optional.of(corte));
        when(atendimentos.buscarIdsOcupacao(anyList(), any(), any())).thenReturn(List.of());
        when(atendimentos.findAllById(anyList())).thenReturn(List.of());
        when(preReservas.ativas(anyList(), any(), any())).thenReturn(Map.of());
    }

    @ParameterizedTest(name = "hoje + {0} dias aceito? {1}")
    @CsvSource({"-1, false", "0, true", "1, true", "30, true", "59, true", "60, true", "61, false", "365, false"})
    void aceitaDeHojeAteSessentaDias(int dias, boolean aceito) {
        LocalDate data = HOJE.plusDays(dias);
        if (aceito) {
            assertEquals(data, consultar(MANHA, data, null).data());
        } else {
            assertThrows(IllegalArgumentException.class, () -> consultar(MANHA, data, null));
        }
    }

    @Test
    void dataNulaERecusada() {
        assertThrows(IllegalArgumentException.class, () -> consultar(MANHA, null, null));
    }

    @Test
    void hojeEADataNoFusoDaFilialENaoEmUtc() {
        Instant noiteEmBelem = Instant.parse("2026-10-07T02:00:00Z");
        assertEquals(HOJE, consultar(noiteEmBelem, HOJE, null).data());
        assertEquals(HOJE.plusDays(60), consultar(noiteEmBelem, HOJE.plusDays(60), null).data());
        assertThrows(IllegalArgumentException.class, () -> consultar(noiteEmBelem, HOJE.plusDays(61), null));

        filial.setFusoHorario("UTC");
        assertThrows(IllegalArgumentException.class, () -> consultar(noiteEmBelem, HOJE, null));
    }

    @Test
    void horariosJaPassadosDeHojeNaoAparecem() {
        Instant dezEQuinze = Instant.parse("2026-10-06T13:15:00Z");
        List<HorarioDisponivelResponse> horarios = consultar(dezEQuinze, HOJE, ana.getId()).horarios();
        assertEquals(LocalDateTime.of(HOJE, java.time.LocalTime.of(10, 15)), horarios.getFirst().inicio());
    }

    @Test
    void respostaIdentificaConsultaEFimDeCadaHorario() {
        ConsultaHorariosResponse resposta = consultar(MANHA, HOJE.plusDays(1), ana.getId());
        assertEquals(filial.getId(), resposta.unidadeId());
        assertEquals(corte.getId(), resposta.servicoId());
        assertEquals("America/Belem", resposta.fusoHorario());
        assertEquals(11, resposta.horarios().size());
        resposta.horarios().forEach(h -> assertEquals(h.inicio().plusMinutes(30), h.fim()));
    }

    @Test
    void resultadoOrdenadoPorInicioEDepoisPorProfissional() {
        List<HorarioDisponivelResponse> horarios = consultar(MANHA, HOJE.plusDays(1), null).horarios();
        assertEquals(22, horarios.size());
        for (int i = 1; i < horarios.size(); i++) {
            HorarioDisponivelResponse anterior = horarios.get(i - 1);
            HorarioDisponivelResponse atual = horarios.get(i);
            assertTrue(anterior.inicio().isBefore(atual.inicio())
                    || anterior.inicio().equals(atual.inicio()) && anterior.profissionalId() < atual.profissionalId());
        }
        assertEquals(List.of(ana.getId(), bruno.getId()),
                horarios.subList(0, 2).stream().map(HorarioDisponivelResponse::profissionalId).toList());
    }

    @Test
    void soProfissionaisHabilitadosEAtivosEntramNaConsulta() {
        bruno.setAtivo(false);
        List<HorarioDisponivelResponse> horarios = consultar(MANHA, HOJE.plusDays(1), null).horarios();
        assertTrue(horarios.stream().allMatch(h -> h.profissionalId().equals(ana.getId())));
        assertThrows(RecursoNaoEncontradoException.class, () -> consultar(MANHA, HOJE.plusDays(1), bruno.getId()));
        assertThrows(RecursoNaoEncontradoException.class, () -> consultar(MANHA, HOJE.plusDays(1), carla.getId()));
    }

    @Test
    void profissionalHabilitadoDeOutraFilialNaoEntraNaConsulta() {
        Unidade outra = new Unidade("Outra filial");
        ReflectionTestUtils.setField(outra, "id", 700L);
        Profissional deFora = new Profissional("Davi", outra);
        ReflectionTestUtils.setField(deFora, "id", 701L);
        corte.substituirProfissionais(Set.of(ana, deFora));

        List<HorarioDisponivelResponse> horarios = consultar(MANHA, HOJE.plusDays(1), null).horarios();
        assertTrue(horarios.stream().allMatch(h -> h.profissionalId().equals(ana.getId())));
        assertThrows(RecursoNaoEncontradoException.class, () -> consultar(MANHA, HOJE.plusDays(1), 701L));
    }

    @Test
    void intervaloNuloDoServicoContaComoZero() {
        LocalDate amanha = HOJE.plusDays(1);
        when(preReservas.ativas(anyList(), any(), any()))
                .thenReturn(Map.of(ana.getId(), List.of(new Ocupacao(amanha.atTime(10, 0), 30, 0))));
        corte.setIntervaloMinutos(null);
        List<LocalDateTime> inicios = consultar(MANHA, amanha, ana.getId()).horarios().stream()
                .map(HorarioDisponivelResponse::inicio).toList();
        assertTrue(inicios.contains(amanha.atTime(9, 30)));
        assertTrue(inicios.contains(amanha.atTime(10, 30)));
        assertEquals(11 - 3, inicios.size());
    }

    @Test
    void servicoSemProfissionalAtivoNaoTemHorarios() {
        corte.substituirProfissionais(Set.of());
        assertEquals(List.of(), consultar(MANHA, HOJE.plusDays(1), null).horarios());
    }

    @Test
    void filialOuServicoForaDoCatalogoGeramNaoEncontrado() {
        corte.setAtivo(false);
        assertThrows(RecursoNaoEncontradoException.class, () -> consultar(MANHA, HOJE, null));
        corte.setAtivo(true);

        Servico deOutraFilial = new Servico(new Unidade("Outra"), "Barba", 30, BigDecimal.TEN);
        ReflectionTestUtils.setField(deOutraFilial.getUnidade(), "id", 999L);
        when(servicos.findById(77L)).thenReturn(Optional.of(deOutraFilial));
        MotorDisponibilidadeService motor = motor(MANHA);
        assertThrows(RecursoNaoEncontradoException.class, () -> motor.consultar(filial.getId(), 77L, HOJE, null));
        assertThrows(RecursoNaoEncontradoException.class, () -> motor.consultar(filial.getId(), 78L, HOJE, null));

        filial.setAtiva(false);
        assertThrows(RecursoNaoEncontradoException.class, () -> consultar(MANHA, HOJE, null));
        assertThrows(RecursoNaoEncontradoException.class, () -> motor.consultar(4242L, corte.getId(), HOJE, null));
    }

    @Test
    void preReservaAtivaOcupaComoAtendimento() {
        LocalDate amanha = HOJE.plusDays(1);
        when(preReservas.ativas(anyList(), any(), any()))
                .thenReturn(Map.of(ana.getId(), List.of(new Ocupacao(amanha.atTime(9, 0), 60, 0))));
        assertEquals(amanha.atTime(10, 0), consultar(MANHA, amanha, ana.getId()).horarios().getFirst().inicio());
    }

    @Test
    void atendimentoAtivoOcupaComADuracaoGravadaEOIntervaloDoServicoValeParaOCandidato() {
        LocalDate amanha = HOJE.plusDays(1);
        Atendimento existente = mock(Atendimento.class);
        when(existente.getProfissional()).thenReturn(ana);
        when(existente.getInicio()).thenReturn(amanha.atTime(10, 0));
        when(existente.getDuracaoMinutos()).thenReturn(30);
        when(existente.getIntervaloMinutos()).thenReturn(0);
        when(atendimentos.buscarIdsOcupacao(anyList(), any(), any())).thenReturn(List.of(1L));
        when(atendimentos.findAllById(List.of(1L))).thenReturn(List.of(existente));
        corte.setIntervaloMinutos(30);

        List<LocalDateTime> inicios = consultar(MANHA, amanha, ana.getId()).horarios().stream()
                .map(HorarioDisponivelResponse::inicio).toList();
        assertEquals(List.of(amanha.atTime(9, 0), amanha.atTime(10, 30), amanha.atTime(10, 45),
                amanha.atTime(11, 0), amanha.atTime(11, 15), amanha.atTime(11, 30)), inicios);
    }

    private ConsultaHorariosResponse consultar(Instant agora, LocalDate data, Long profissionalId) {
        return motor(agora).consultar(filial.getId(), corte.getId(), data, profissionalId);
    }

    private MotorDisponibilidadeService motor(Instant agora) {
        return new MotorDisponibilidadeService(unidades, servicos, atendimentos, preReservas, regras.calculadora(),
                new CalculadoraHorarios(), Clock.fixed(agora, ZoneOffset.UTC),
                new br.ufpa.dsai.estilomarcado.catalogo.condicao.CondicoesDoAtendimento(
                        mock(br.ufpa.dsai.estilomarcado.catalogo.condicao.CondicaoProfissionalServicoRepository.class)));
    }
}
