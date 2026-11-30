package br.ufpa.dsai.estilomarcado.disponibilidade.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.agendamento.repository.AtendimentoRepository;
import br.ufpa.dsai.estilomarcado.agendamento.PreReservaOcupacao;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RecursoNaoEncontradoException;
import br.ufpa.dsai.estilomarcado.catalogo.condicao.CondicoesDoAtendimento;
import br.ufpa.dsai.estilomarcado.catalogo.condicao.CondicoesEfetivas;
import br.ufpa.dsai.estilomarcado.catalogo.model.Profissional;
import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;
import br.ufpa.dsai.estilomarcado.catalogo.model.Unidade;
import br.ufpa.dsai.estilomarcado.catalogo.repository.ServicoRepository;
import br.ufpa.dsai.estilomarcado.catalogo.repository.UnidadeRepository;
import br.ufpa.dsai.estilomarcado.disponibilidade.api.dto.ConsultaHorariosResponse;
import br.ufpa.dsai.estilomarcado.disponibilidade.api.dto.HorarioDisponivelResponse;
import br.ufpa.dsai.estilomarcado.disponibilidade.service.CalculadoraHorarios.Ocupacao;

@Service
public class MotorDisponibilidadeService {

    private final UnidadeRepository unidades;
    private final ServicoRepository servicos;
    private final AtendimentoRepository atendimentos;
    private final PreReservaOcupacao preReservas;
    private final CalculadoraJanelas janelas;
    private final CalculadoraHorarios calculadora;
    private final Clock clock;
    private final CondicoesDoAtendimento condicoes;

    public MotorDisponibilidadeService(UnidadeRepository unidades, ServicoRepository servicos,
            AtendimentoRepository atendimentos, PreReservaOcupacao preReservas, CalculadoraJanelas janelas,
            CalculadoraHorarios calculadora, Clock clock, CondicoesDoAtendimento condicoes) {
        this.unidades = unidades;
        this.servicos = servicos;
        this.atendimentos = atendimentos;
        this.preReservas = preReservas;
        this.janelas = janelas;
        this.calculadora = calculadora;
        this.clock = clock;
        this.condicoes = condicoes;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ConsultaHorariosResponse consultar(Long unidadeId, Long servicoId, LocalDate data,
                                              Long profissionalId) {
        Unidade unidade = unidades.findById(unidadeId)
                .filter(Unidade::isAtiva)
                .orElseThrow(() -> new RecursoNaoEncontradoException("filial nao encontrada"));
        Servico servico = servicos.findById(servicoId)
                .filter(Servico::isAtivo)
                .filter(item -> item.getUnidade().getId().equals(unidadeId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("servico nao encontrado"));
        ZoneId fuso = ZoneId.of(unidade.getFusoHorario());
        Instant agora = clock.instant();
        LocalDate hoje = agora.atZone(fuso).toLocalDate();
        if (data == null || data.isBefore(hoje) || data.isAfter(hoje.plusDays(60))) {
            throw new IllegalArgumentException("data deve estar entre hoje e os proximos 60 dias");
        }

        List<Profissional> elegiveis = servico.getProfissionais().stream()
                .filter(Profissional::isAtivo)
                .filter(item -> item.getUnidade().getId().equals(unidadeId))
                .filter(item -> profissionalId == null || profissionalId.equals(item.getId()))
                .toList();
        if (profissionalId != null && elegiveis.isEmpty()) {
            throw new RecursoNaoEncontradoException("profissional nao encontrado");
        }

        Map<Long, List<Ocupacao>> ocupacoes = elegiveis.isEmpty() ? Map.of()
                : atendimentos.findAllById(atendimentos.buscarIdsOcupacao(
                                elegiveis.stream().map(Profissional::getId).toList(),
                                data.atStartOfDay(), data.plusDays(1).atStartOfDay()))
                        .stream().collect(Collectors.groupingBy(a -> a.getProfissional().getId(),
                                Collectors.mapping(a -> new Ocupacao(a.getInicio(),
                                        a.getDuracaoMinutos(), a.getIntervaloMinutos()), Collectors.toList())));
        Map<Long, List<Ocupacao>> ocupacoesProvisorias = preReservas.ativas(
                elegiveis.stream().map(Profissional::getId).toList(),
                data.atStartOfDay(), data.plusDays(1).atStartOfDay());
        Map<Long, List<JanelaTrabalho>> janelasDoDia = janelas.calcularEmLote(elegiveis, data);
        // Cada profissional reserva o proprio tempo: duracao e intervalo efetivos dele.
        Map<Long, CondicoesEfetivas> condicoesDoDia = elegiveis.isEmpty() ? Map.of()
                : condicoes.porProfissional(servico);

        List<HorarioDisponivelResponse> horarios = elegiveis.stream()
                .flatMap(profissional -> {
                    CondicoesEfetivas dele = condicoesDoDia.getOrDefault(profissional.getId(),
                            CondicoesEfetivas.doServico(servico));
                    return calculadora.calcular(data, fuso, agora,
                                    janelasDoDia.getOrDefault(profissional.getId(), List.of()),
                                    java.util.stream.Stream.concat(
                                            ocupacoes.getOrDefault(profissional.getId(), List.<Ocupacao>of()).stream(),
                                            ocupacoesProvisorias.getOrDefault(profissional.getId(), List.<Ocupacao>of())
                                                    .stream())
                                            .toList(),
                                    dele.duracaoMinutos(), dele.intervaloMinutos())
                            .stream().map(inicio -> new HorarioDisponivelResponse(profissional.getId(),
                                    inicio, inicio.plusMinutes(dele.duracaoMinutos())));
                })
                .sorted(Comparator.comparing(HorarioDisponivelResponse::inicio)
                        .thenComparing(HorarioDisponivelResponse::profissionalId))
                .distinct().toList();
        return new ConsultaHorariosResponse(unidadeId, servicoId, data, fuso.getId(), horarios);
    }
}
