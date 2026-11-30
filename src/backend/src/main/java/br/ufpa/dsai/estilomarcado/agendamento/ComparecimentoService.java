package br.ufpa.dsai.estilomarcado.agendamento;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.agendamento.AgendamentoService.Resposta;
import br.ufpa.dsai.estilomarcado.agendamento.model.Atendimento;
import br.ufpa.dsai.estilomarcado.agendamento.model.AtendimentoStatus;
import br.ufpa.dsai.estilomarcado.agendamento.repository.AtendimentoRepository;
import br.ufpa.dsai.estilomarcado.autenticacao.model.PerfilUsuario;
import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.autenticacao.repository.UsuarioRepository;
import br.ufpa.dsai.estilomarcado.autenticacao.security.UsuarioAtual;
import br.ufpa.dsai.estilomarcado.autenticacao.security.UsuarioPrincipal;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RecursoNaoEncontradoException;
import br.ufpa.dsai.estilomarcado.catalogo.model.Unidade;
import br.ufpa.dsai.estilomarcado.catalogo.repository.UnidadeRepository;
import br.ufpa.dsai.estilomarcado.painel.service.PainelProfissionalService;

/**
 * Registro de comparecimento: depois do inicio, a equipe marca se o cliente
 * compareceu ({@code REALIZADO}) ou faltou ({@code NAO_COMPARECEU}).
 */
@Service
public class ComparecimentoService {

    static final int LIMITE_TEXTO = 500;
    static final int MINIMO_MOTIVO = 3;
    static final int LIMITE_LOTE = 100;
    /** Quantos dias antes de hoje entram nos pendentes atrasados. */
    static final int DIAS_ATRASADOS = 7;

    private final AgendamentoService agenda;
    private final AtendimentoRepository atendimentos;
    private final UsuarioRepository usuarios;
    private final UsuarioAtual atual;
    private final Clock clock;
    private final PrazoDeCorrecao prazoCorrecao;
    private final ApplicationEventPublisher publicador;
    private final PainelProfissionalService painel;
    private final JdbcTemplate jdbc;
    private final UnidadeRepository unidades;

    public ComparecimentoService(AgendamentoService agenda, AtendimentoRepository atendimentos,
                                 UsuarioRepository usuarios, UsuarioAtual atual, Clock clock,
                                 ApplicationEventPublisher publicador, PainelProfissionalService painel,
                                 JdbcTemplate jdbc, PrazoDeCorrecao prazoCorrecao, UnidadeRepository unidades) {
        this.agenda = agenda;
        this.atendimentos = atendimentos;
        this.usuarios = usuarios;
        this.atual = atual;
        this.clock = clock;
        this.prazoCorrecao = prazoCorrecao;
        this.publicador = publicador;
        this.painel = painel;
        this.jdbc = jdbc;
        this.unidades = unidades;
    }

    /**
     * Registra o resultado de um atendimento em aberto cujo inicio ja chegou.
     * Repetir o resultado ja gravado nao muda nada.
     */
    @Transactional
    public Resposta registrar(Long id, AtendimentoStatus resultado, String observacao) {
        UsuarioPrincipal sessao = atual.get();
        exigirResultado(resultado);
        String texto = textoOpcional(observacao, "observacao");
        Atendimento a = agenda.travarAtendimento(id);
        exigirRegistrador(sessao, a);
        registrarNoAtendimento(a, sessao, resultado, texto);
        return agenda.resposta(a, sessao);
    }

    /**
     * Registra o mesmo resultado em varios atendimentos da filial, tudo ou
     * nada. Os itens sao travados por profissional e depois por atendimento,
     * para dois lotes simultaneos nunca se esperarem em ordem inversa.
     */
    @Transactional
    public List<Resposta> registrarLote(Long unidadeId, AtendimentoStatus resultado, List<Long> ids,
                                        String observacao) {
        UsuarioPrincipal sessao = atual.get();
        agenda.exigirEquipe(sessao, unidadeId);
        exigirResultado(resultado);
        String texto = textoOpcional(observacao, "observacao");
        if (ids == null || ids.isEmpty() || ids.size() > LIMITE_LOTE || ids.contains(null)) {
            throw new IllegalArgumentException("informe de 1 a " + LIMITE_LOTE + " atendimentos");
        }
        List<Long> distintos = List.copyOf(new LinkedHashSet<>(ids));
        List<Atendimento> encontrados = atendimentos.findAllById(distintos);
        for (Long id : distintos) {
            boolean daFilial = encontrados.stream().anyMatch(a -> a.getId().equals(id)
                    && a.getProfissional().getUnidade().getId().equals(unidadeId));
            if (!daFilial) {
                throw new RecursoNaoEncontradoException("atendimento " + id + " nao encontrado");
            }
        }
        List<Atendimento> registrados = encontrados.stream()
                .sorted(Comparator.comparing((Atendimento a) -> a.getProfissional().getId())
                        .thenComparing(Atendimento::getId))
                .map(a -> registrarItemDoLote(a.getId(), sessao, resultado, texto))
                .toList();
        return registrados.stream()
                .sorted(Comparator.comparing(Atendimento::getInicio).thenComparing(Atendimento::getId))
                .map(a -> agenda.resposta(a, sessao))
                .toList();
    }

    private Atendimento registrarItemDoLote(Long id, UsuarioPrincipal sessao, AtendimentoStatus resultado,
                                            String observacao) {
        Atendimento a = agenda.travarAtendimento(id);
        try {
            registrarNoAtendimento(a, sessao, resultado, observacao);
        } catch (AgendamentoConflitoException ex) {
            throw new AgendamentoConflitoException(ex.getCodigo(), "atendimento " + id + ": " + ex.getMessage());
        }
        return a;
    }

    /** Valida e grava o primeiro registro; nao faz nada se o resultado pedido ja estiver gravado. */
    private void registrarNoAtendimento(Atendimento a, UsuarioPrincipal sessao, AtendimentoStatus resultado,
                                        String observacao) {
        if (a.getStatus() == resultado) {
            return;
        }
        if (a.getStatus() == AtendimentoStatus.CANCELADO) {
            throw new AgendamentoConflitoException("AGENDAMENTO_CANCELADO", "agendamento cancelado");
        }
        if (a.getStatus().registrado()) {
            throw new AgendamentoConflitoException("COMPARECIMENTO_JA_REGISTRADO",
                    "comparecimento ja registrado; use a correcao");
        }
        if (a.inicioNoTempo().isAfter(clock.instant())) {
            throw new AgendamentoConflitoException("AGENDAMENTO_NAO_INICIADO", "agendamento ainda nao iniciado");
        }
        gravar(a, sessao, resultado, observacao, tipoDoRegistro(resultado), null);
    }

    /**
     * Troca REALIZADO por NAO_COMPARECEU, ou o contrario, dentro do prazo
     * contado do ultimo registro. O motivo fica no evento de auditoria.
     */
    @Transactional
    public Resposta corrigir(Long id, AtendimentoStatus resultado, String motivo) {
        UsuarioPrincipal sessao = atual.get();
        exigirResultado(resultado);
        String justificativa = textoOpcional(motivo, "motivo");
        if (justificativa == null || justificativa.length() < MINIMO_MOTIVO) {
            throw new IllegalArgumentException("motivo obrigatorio, de " + MINIMO_MOTIVO + " a "
                    + LIMITE_TEXTO + " caracteres");
        }
        Atendimento a = agenda.travarAtendimento(id);
        exigirRegistrador(sessao, a);
        if (!a.getStatus().registrado()) {
            throw new AgendamentoConflitoException("COMPARECIMENTO_NAO_REGISTRADO", "comparecimento ainda nao registrado");
        }
        if (a.getStatus() == resultado) {
            throw new AgendamentoConflitoException("COMPARECIMENTO_SEM_MUDANCA", "resultado ja registrado");
        }
        if (prazoCorrecao.encerrado(a, clock.instant())) {
            throw new AgendamentoConflitoException("PRAZO_CORRECAO_ENCERRADO", "prazo de correcao encerrado");
        }
        gravar(a, sessao, resultado, null, "CORRECAO_REGISTRO", justificativa);
        return agenda.resposta(a, sessao);
    }

    /** Grava o resultado, o evento de auditoria e publica o evento de dominio. */
    private void gravar(Atendimento a, UsuarioPrincipal sessao, AtendimentoStatus resultado, String observacao,
                        String tipo, String motivo) {
        AtendimentoStatus anterior = a.getStatus();
        Usuario autor = usuarios.getReferenceById(sessao.id());
        a.registrarComparecimento(resultado, autor, clock.instant(), observacao);
        atendimentos.flush();
        Long eventoId = agenda.gravarEvento(a, autor, tipo, anterior, a.getInicio(), motivo);
        publicador.publishEvent(ComparecimentoRegistrado.de(eventoId, a, anterior));
    }

    /** Linha da auditoria do comparecimento de um atendimento. */
    public record EventoDeRegistro(Long id, String tipo, Long autorId, String autorNome, Instant ocorridoEm,
                                   AtendimentoStatus estadoAnterior, AtendimentoStatus estadoNovo, String motivo) {}

    /** Registros e correcoes do atendimento, do mais antigo ao mais novo. */
    @Transactional(readOnly = true)
    public List<EventoDeRegistro> historico(Long id) {
        UsuarioPrincipal sessao = atual.get();
        Atendimento a = atendimentos.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("agendamento nao encontrado"));
        exigirRegistrador(sessao, a);
        return jdbc.query("""
                select e.id, e.tipo, e.autor_id, u.nome, e.ocorrido_em, e.estado_anterior, e.estado_novo, e.motivo
                  from agendamento_evento e join usuario u on u.id = e.autor_id
                 where e.atendimento_id = ? and e.tipo in ('COMPARECIMENTO', 'FALTA', 'CORRECAO_REGISTRO')
                 order by e.id
                """, (rs, linha) -> new EventoDeRegistro(rs.getLong(1), rs.getString(2), rs.getLong(3),
                        rs.getString(4), rs.getTimestamp(5).toInstant(),
                        AtendimentoStatus.valueOf(rs.getString(6)), AtendimentoStatus.valueOf(rs.getString(7)),
                        rs.getString(8)), id);
    }

    /** Pendentes de registro da filial no periodo, para a recepcao e o administrador. */
    @Transactional(readOnly = true)
    public List<Resposta> pendentesDaUnidade(Long unidadeId, LocalDate de, LocalDate ate, Long profissionalId) {
        UsuarioPrincipal sessao = atual.get();
        agenda.exigirEquipe(sessao, unidadeId);
        return pendentes(sessao, unidadeId, profissionalId, de, ate);
    }

    /** Pendentes de registro da agenda do profissional da sessao. */
    @Transactional(readOnly = true)
    public List<Resposta> pendentesDoProfissional(LocalDate de, LocalDate ate) {
        UsuarioPrincipal sessao = atual.get();
        Long profissionalId = painel.profissionalDaSessao().getId();
        return pendentes(sessao, null, profissionalId, de, ate);
    }

    /** Pendentes de um dia no calendario da filial, com o fuso usado no calculo. */
    public record PendentesDoDia(LocalDate data, String fusoHorario, List<Resposta> itens) {}

    /** Pendentes da filial no dia anterior ao de hoje no fuso da filial. */
    @Transactional(readOnly = true)
    public PendentesDoDia pendentesDoDiaAnteriorDaUnidade(Long unidadeId, Long profissionalId) {
        UsuarioPrincipal sessao = atual.get();
        return doDiaAnterior(sessao, unidadeDaEquipe(sessao, unidadeId), unidadeId, profissionalId);
    }

    /** Pendentes da agenda do profissional da sessao no dia anterior, no fuso da filial dele. */
    @Transactional(readOnly = true)
    public PendentesDoDia pendentesDoDiaAnteriorDoProfissional() {
        UsuarioPrincipal sessao = atual.get();
        var profissional = painel.profissionalDaSessao();
        return doDiaAnterior(sessao, profissional.getUnidade(), null, profissional.getId());
    }

    /** Quantos pendentes ficaram em cada dia, entre os dias atrasados. */
    public record DiaComPendentes(LocalDate data, long total) {}

    /** Pendentes dos dias anteriores a hoje, do mais recente ao mais antigo, so dos dias com algum. */
    public record PendentesAtrasados(LocalDate de, LocalDate ate, String fusoHorario, long total,
                                     List<DiaComPendentes> dias) {}

    /** Pendentes da filial nos 7 dias anteriores a hoje, no fuso da filial. */
    @Transactional(readOnly = true)
    public PendentesAtrasados pendentesAtrasadosDaUnidade(Long unidadeId, Long profissionalId) {
        UsuarioPrincipal sessao = atual.get();
        return atrasados(sessao, unidadeDaEquipe(sessao, unidadeId), unidadeId, profissionalId);
    }

    /** Pendentes da agenda do profissional da sessao nos 7 dias anteriores a hoje. */
    @Transactional(readOnly = true)
    public PendentesAtrasados pendentesAtrasadosDoProfissional() {
        UsuarioPrincipal sessao = atual.get();
        var profissional = painel.profissionalDaSessao();
        return atrasados(sessao, profissional.getUnidade(), null, profissional.getId());
    }

    private PendentesAtrasados atrasados(UsuarioPrincipal sessao, Unidade unidade, Long unidadeId,
                                         Long profissionalId) {
        LocalDate ate = diaAnterior(clock.instant(), unidade.getFusoHorario());
        LocalDate de = ate.minusDays(DIAS_ATRASADOS - 1L);
        TreeMap<LocalDate, Long> porDia = pendentes(sessao, unidadeId, profissionalId, de, ate).stream()
                .collect(Collectors.groupingBy(item -> item.inicio().toLocalDate(), TreeMap::new,
                        Collectors.counting()));
        List<DiaComPendentes> dias = porDia.descendingMap().entrySet().stream()
                .map(dia -> new DiaComPendentes(dia.getKey(), dia.getValue()))
                .toList();
        long total = dias.stream().mapToLong(DiaComPendentes::total).sum();
        return new PendentesAtrasados(de, ate, unidade.getFusoHorario(), total, dias);
    }

    private Unidade unidadeDaEquipe(UsuarioPrincipal sessao, Long unidadeId) {
        agenda.exigirEquipe(sessao, unidadeId);
        return unidades.findById(unidadeId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("filial nao encontrada"));
    }

    private PendentesDoDia doDiaAnterior(UsuarioPrincipal sessao, Unidade unidade, Long unidadeId,
                                         Long profissionalId) {
        LocalDate ontem = diaAnterior(clock.instant(), unidade.getFusoHorario());
        return new PendentesDoDia(ontem, unidade.getFusoHorario(),
                pendentes(sessao, unidadeId, profissionalId, ontem, ontem));
    }

    /** Dia de calendario anterior ao instante informado, no fuso da filial. */
    static LocalDate diaAnterior(Instant agora, String fusoHorario) {
        return agora.atZone(ZoneId.of(fusoHorario)).toLocalDate().minusDays(1);
    }

    private List<Resposta> pendentes(UsuarioPrincipal sessao, Long unidadeId, Long profissionalId,
                                     LocalDate de, LocalDate ate) {
        validarPeriodo(de, ate);
        Instant agora = clock.instant();
        return atendimentos.buscarEmAberto(unidadeId, profissionalId, de.atStartOfDay(), ate.plusDays(1).atStartOfDay())
                .stream()
                .filter(a -> a.pendenteDeRegistro(agora))
                .map(a -> agenda.resposta(a, sessao))
                .toList();
    }

    static void validarPeriodo(LocalDate de, LocalDate ate) {
        if (de == null || ate == null || de.isAfter(ate) || ate.isAfter(de.plusDays(30))) {
            throw new IllegalArgumentException("periodo de ate 31 dias obrigatorio");
        }
    }

    static String tipoDoRegistro(AtendimentoStatus resultado) {
        return resultado == AtendimentoStatus.REALIZADO ? "COMPARECIMENTO" : "FALTA";
    }

    /**
     * Profissional so na propria agenda; recepcao e administrador na propria
     * filial. Atendimento fora do alcance da sessao responde como inexistente.
     */
    static void exigirRegistrador(UsuarioPrincipal sessao, Atendimento a) {
        PerfilUsuario perfil = sessao.perfil();
        if (perfil == PerfilUsuario.CLIENTE) {
            throw new AccessDeniedException("acesso negado");
        }
        boolean mesmaFilial = a.getProfissional().getUnidade().getId().equals(sessao.unidadeId());
        boolean alcance = perfil == PerfilUsuario.PROFISSIONAL
                ? mesmaFilial && a.getProfissional().getId().equals(sessao.profissionalId())
                : mesmaFilial;
        if (!alcance) {
            throw new RecursoNaoEncontradoException("agendamento nao encontrado");
        }
    }

    static void exigirResultado(AtendimentoStatus resultado) {
        if (resultado == null || !resultado.registrado()) {
            throw new IllegalArgumentException("resultado deve ser REALIZADO ou NAO_COMPARECEU");
        }
    }

    /** Apara o texto; vazio vira nulo e mais de 500 caracteres e recusado. */
    static String textoOpcional(String texto, String campo) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String limpo = texto.trim();
        if (limpo.length() > LIMITE_TEXTO) {
            throw new IllegalArgumentException(campo + " excede " + LIMITE_TEXTO + " caracteres");
        }
        return limpo;
    }
}
