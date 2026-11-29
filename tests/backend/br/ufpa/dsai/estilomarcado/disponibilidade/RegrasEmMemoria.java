package br.ufpa.dsai.estilomarcado.disponibilidade;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;

import org.springframework.test.util.ReflectionTestUtils;

import br.ufpa.dsai.estilomarcado.catalogo.model.Profissional;
import br.ufpa.dsai.estilomarcado.catalogo.model.Unidade;
import br.ufpa.dsai.estilomarcado.disponibilidade.model.Afastamento;
import br.ufpa.dsai.estilomarcado.disponibilidade.model.BloqueioAgenda;
import br.ufpa.dsai.estilomarcado.disponibilidade.model.ExcecaoJornada;
import br.ufpa.dsai.estilomarcado.disponibilidade.model.ExcecaoJornadaIntervalo;
import br.ufpa.dsai.estilomarcado.disponibilidade.model.JornadaIntervalo;
import br.ufpa.dsai.estilomarcado.disponibilidade.model.TipoAfastamento;
import br.ufpa.dsai.estilomarcado.disponibilidade.model.TipoExcecaoJornada;
import br.ufpa.dsai.estilomarcado.disponibilidade.repository.AfastamentoRepository;
import br.ufpa.dsai.estilomarcado.disponibilidade.repository.BloqueioAgendaRepository;
import br.ufpa.dsai.estilomarcado.disponibilidade.repository.ExcecaoJornadaRepository;
import br.ufpa.dsai.estilomarcado.disponibilidade.repository.FeriadoRepository;
import br.ufpa.dsai.estilomarcado.disponibilidade.repository.JornadaIntervaloRepository;
import br.ufpa.dsai.estilomarcado.disponibilidade.service.CalculadoraJanelas;

/**
 * Regras de disponibilidade guardadas em listas, com os repositorios da
 * {@link CalculadoraJanelas} respondendo a partir delas. Permite montar
 * cenarios de jornada, folga, feriado, afastamento e bloqueio sem banco e
 * comparar o calculo individual com o calculo em lote.
 */
final class RegrasEmMemoria {

    private final AtomicLong ids = new AtomicLong();
    private final List<JornadaIntervalo> jornadas = new ArrayList<>();
    private final List<ExcecaoJornada> excecoes = new ArrayList<>();
    private final List<Afastamento> afastamentos = new ArrayList<>();
    private final List<LocalDate> feriados = new ArrayList<>();
    private final List<BloqueioAgenda> bloqueios = new ArrayList<>();

    final Unidade unidade = comId(new Unidade("Filial de teste"));

    Profissional profissional(String nome) {
        return comId(new Profissional(nome, unidade));
    }

    RegrasEmMemoria jornada(Profissional profissional, int diaSemana, String inicio, String fim) {
        jornadas.add(comId(new JornadaIntervalo(profissional, diaSemana, LocalTime.parse(inicio),
                LocalTime.parse(fim))));
        return this;
    }

    RegrasEmMemoria folga(Profissional profissional, LocalDate data) {
        excecoes.add(comId(new ExcecaoJornada(profissional, data, TipoExcecaoJornada.FOLGA)));
        return this;
    }

    /** Jornada especial com pares de horas: "09:00", "11:00", "14:00", "16:00"... */
    RegrasEmMemoria jornadaEspecial(Profissional profissional, LocalDate data, String... horas) {
        ExcecaoJornada excecao = comId(new ExcecaoJornada(profissional, data, TipoExcecaoJornada.JORNADA_ESPECIAL));
        List<ExcecaoJornadaIntervalo> intervalos = new ArrayList<>();
        for (int i = 0; i < horas.length; i += 2) {
            intervalos.add(comId(new ExcecaoJornadaIntervalo(LocalTime.parse(horas[i]), LocalTime.parse(horas[i + 1]))));
        }
        excecao.substituirIntervalos(intervalos);
        excecoes.add(excecao);
        return this;
    }

    RegrasEmMemoria afastamento(Profissional profissional, LocalDate inicio, LocalDate fim) {
        afastamentos.add(comId(new Afastamento(profissional, inicio, fim, TipoAfastamento.FERIAS)));
        return this;
    }

    RegrasEmMemoria feriado(LocalDate data) {
        feriados.add(data);
        return this;
    }

    /** Bloqueio parcial; {@code profissional} nulo vale para a filial inteira. */
    RegrasEmMemoria bloqueio(Profissional profissional, LocalDate data, String inicio, String fim) {
        bloqueios.add(comId(new BloqueioAgenda(unidade, profissional, data, false, LocalTime.parse(inicio),
                LocalTime.parse(fim), null, null)));
        return this;
    }

    RegrasEmMemoria bloqueioDiaInteiro(Profissional profissional, LocalDate data) {
        bloqueios.add(comId(new BloqueioAgenda(unidade, profissional, data, true, null, null, null, null)));
        return this;
    }

    CalculadoraJanelas calculadora() {
        return new CalculadoraJanelas(repositorioJornadas(), repositorioExcecoes(), repositorioAfastamentos(),
                repositorioFeriados(), repositorioBloqueios());
    }

    private JornadaIntervaloRepository repositorioJornadas() {
        JornadaIntervaloRepository repositorio = mock(JornadaIntervaloRepository.class);
        when(repositorio.findByProfissionalIdOrderByDiaSemanaAscHoraInicioAsc(any())).thenAnswer(chamada ->
                filtrar(jornadas, j -> j.getProfissional().getId().equals(chamada.getArgument(0)),
                        Comparator.comparing(JornadaIntervalo::getDiaSemana)
                                .thenComparing(JornadaIntervalo::getHoraInicio)));
        when(repositorio.findByProfissionalIdInAndDiaSemanaOrderByHoraInicioAsc(anyList(), anyInt()))
                .thenAnswer(chamada -> filtrar(jornadas,
                        j -> idEm(chamada.getArgument(0), j.getProfissional())
                                && j.getDiaSemana() == (int) chamada.getArgument(1),
                        Comparator.comparing(JornadaIntervalo::getHoraInicio)));
        return repositorio;
    }

    private ExcecaoJornadaRepository repositorioExcecoes() {
        ExcecaoJornadaRepository repositorio = mock(ExcecaoJornadaRepository.class);
        when(repositorio.findByProfissionalIdAndData(any(), any())).thenAnswer(chamada -> Optional.ofNullable(
                excecoes.stream().filter(e -> e.getProfissional().getId().equals(chamada.getArgument(0))
                        && e.getData().equals(chamada.getArgument(1))).findFirst().orElse(null)));
        when(repositorio.findDoDiaComIntervalos(anyList(), any())).thenAnswer(chamada -> filtrar(excecoes,
                e -> idEm(chamada.getArgument(0), e.getProfissional()) && e.getData().equals(chamada.getArgument(1)),
                Comparator.comparing(ExcecaoJornada::getId)));
        return repositorio;
    }

    private AfastamentoRepository repositorioAfastamentos() {
        AfastamentoRepository repositorio = mock(AfastamentoRepository.class);
        when(repositorio.existsByProfissionalIdAndDataInicioLessThanEqualAndDataFimGreaterThanEqual(any(), any(), any()))
                .thenAnswer(chamada -> afastamentos.stream().anyMatch(a ->
                        a.getProfissional().getId().equals(chamada.getArgument(0))
                                && cobre(a, chamada.getArgument(1))));
        when(repositorio.findByProfissionalIdInAndDataInicioLessThanEqualAndDataFimGreaterThanEqual(anyList(), any(), any()))
                .thenAnswer(chamada -> filtrar(afastamentos,
                        a -> idEm(chamada.getArgument(0), a.getProfissional()) && cobre(a, chamada.getArgument(1)),
                        Comparator.comparing(Afastamento::getId)));
        return repositorio;
    }

    private FeriadoRepository repositorioFeriados() {
        FeriadoRepository repositorio = mock(FeriadoRepository.class);
        when(repositorio.existsByUnidadeIdAndData(any(), any()))
                .thenAnswer(chamada -> feriados.contains(chamada.getArgument(1)));
        return repositorio;
    }

    private BloqueioAgendaRepository repositorioBloqueios() {
        BloqueioAgendaRepository repositorio = mock(BloqueioAgendaRepository.class);
        Comparator<BloqueioAgenda> ordem = Comparator.comparing(BloqueioAgenda::getId);
        when(repositorio.findByUnidadeIdAndDataAndProfissionalIsNull(any(), any())).thenAnswer(chamada ->
                filtrar(bloqueios, b -> b.getProfissional() == null && b.getData().equals(chamada.getArgument(1)), ordem));
        when(repositorio.findByProfissionalIdAndData(any(), any())).thenAnswer(chamada -> filtrar(bloqueios,
                b -> b.getProfissional() != null && b.getProfissional().getId().equals(chamada.getArgument(0))
                        && b.getData().equals(chamada.getArgument(1)), ordem));
        when(repositorio.findByUnidadeIdAndData(any(), any())).thenAnswer(chamada ->
                filtrar(bloqueios, b -> b.getData().equals(chamada.getArgument(1)), ordem));
        return repositorio;
    }

    private static boolean cobre(Afastamento afastamento, LocalDate data) {
        return !afastamento.getDataInicio().isAfter(data) && !afastamento.getDataFim().isBefore(data);
    }

    private static boolean idEm(Collection<?> ids, Profissional profissional) {
        return ids.contains(profissional.getId());
    }

    private static <T> List<T> filtrar(List<T> itens, Predicate<T> filtro, Comparator<T> ordem) {
        return itens.stream().filter(filtro).sorted(ordem).toList();
    }

    private <T> T comId(T entidade) {
        ReflectionTestUtils.setField(entidade, "id", ids.incrementAndGet());
        return entidade;
    }
}
