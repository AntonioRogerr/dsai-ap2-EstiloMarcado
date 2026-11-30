package br.ufpa.dsai.estilomarcado.relatorio;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.autenticacao.model.PerfilUsuario;
import br.ufpa.dsai.estilomarcado.autenticacao.security.UsuarioAtual;
import br.ufpa.dsai.estilomarcado.autenticacao.security.UsuarioPrincipal;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RecursoNaoEncontradoException;
import br.ufpa.dsai.estilomarcado.relatorio.MontagemDoRelatorio.Linha;
import br.ufpa.dsai.estilomarcado.relatorio.MontagemDoRelatorio.LinhaDoPeriodo;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoRepository.Categoria;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoRepository.ClienteComFaltas;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoRepository.FaltaDoCliente;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoRepository.Recorte;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoRepository.RetornoPorProfissional;

/**
 * Relatorio de comparecimento da filial: taxas por profissional, servico e
 * periodo e clientes com faltas recorrentes. So administrador e recepcao da
 * propria filial; outra filial responde como inexistente.
 */
@Service
public class RelatorioDeComparecimentoService {

    public static final int MINIMO_FALTAS_PADRAO = 2;
    public static final int MINIMO_FALTAS_MAXIMO = 20;
    public static final int LIMITE_CLIENTES = 200;

    /** Filtros comuns a todas as visoes, lidos da URL; servico, profissional e categoria sao opcionais. */
    public record Filtros(@DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                          Long servicoId, Long profissionalId, Long categoriaId) {}

    public record Relatorio(Instant geradoEm, long unidadeId, String fusoHorario, LocalDate de, LocalDate ate,
                            Agrupamento agrupamento, Long servicoId, Long profissionalId, Indicadores total,
                            List<Linha> porProfissional, List<Linha> porServico, List<LinhaDoPeriodo> porPeriodo,
                            List<Linha> porDiaDaSemana, List<Linha> porHorario, PeriodoAnterior periodoAnterior,
                            Long categoriaId, List<Linha> porCategoria, List<Categoria> categorias) {}

    /** Mesmo recorte no periodo anterior de mesmo tamanho, para a tela calcular a variacao. */
    public record PeriodoAnterior(LocalDate de, LocalDate ate, Indicadores total, List<Linha> porProfissional,
                                  List<Linha> porServico, List<Linha> porCategoria) {}

    public record ClienteFaltoso(long clienteId, String nome, String telefone, long faltas, long realizados,
                                 long pendentes, BigDecimal taxaFaltas, LocalDateTime ultimaFalta) {}

    public record FaltasRecorrentes(Instant geradoEm, long unidadeId, LocalDate de, LocalDate ate,
                                    int minimoFaltas, Long servicoId, Long profissionalId, boolean limitado,
                                    List<ClienteFaltoso> clientes) {}

    public record FaltasDoCliente(long clienteId, String nome, LocalDate de, LocalDate ate,
                                  List<FaltaDoCliente> faltas) {}

    public record Retorno(Instant geradoEm, long unidadeId, LocalDate de, LocalDate ate, RetornoDepoisDaFalta total,
                          List<RetornoPorProfissional> porProfissional) {}

    private final RelatorioDeComparecimentoRepository consultas;
    private final UsuarioAtual atual;
    private final Clock clock;

    public RelatorioDeComparecimentoService(RelatorioDeComparecimentoRepository consultas, UsuarioAtual atual,
                                            Clock clock) {
        this.consultas = consultas;
        this.atual = atual;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Relatorio relatorio(long unidadeId, Filtros filtros, Agrupamento agrupamento) {
        Recorte recorte = recortar(unidadeId, filtros);
        String fuso = consultas.fusoDaFilial(unidadeId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("filial nao encontrada"));
        Instant agora = clock.instant();
        var montagem = new MontagemDoRelatorio(consultas.celulas(recorte, agora));
        PeriodoDoRelatorio anterior = recorte.periodo().anterior();
        var montagemAnterior = new MontagemDoRelatorio(consultas.celulas(
                new Recorte(unidadeId, anterior, recorte.servicoId(), recorte.profissionalId(), recorte.categoriaId()),
                agora));
        return new Relatorio(agora, unidadeId, fuso, filtros.de(), filtros.ate(), agrupamento,
                filtros.servicoId(), filtros.profissionalId(), montagem.total(), montagem.porProfissional(),
                montagem.porServico(), montagem.porPeriodo(recorte.periodo(), agrupamento),
                montagem.porDiaDaSemana(), montagem.porHorario(),
                new PeriodoAnterior(anterior.de(), anterior.ate(), montagemAnterior.total(),
                        montagemAnterior.porProfissional(), montagemAnterior.porServico(),
                        montagemAnterior.porCategoria()),
                filtros.categoriaId(), montagem.porCategoria(), consultas.categoriasDaFilial(unidadeId));
    }

    @Transactional(readOnly = true)
    public FaltasRecorrentes faltasRecorrentes(long unidadeId, Filtros filtros, Integer minimoFaltas) {
        Recorte recorte = recortar(unidadeId, filtros);
        int minimo = minimoFaltas(minimoFaltas);
        Instant agora = clock.instant();
        List<ClienteComFaltas> encontrados = consultas.clientesComFaltas(recorte, agora, minimo, LIMITE_CLIENTES + 1);
        boolean limitado = encontrados.size() > LIMITE_CLIENTES;
        List<ClienteFaltoso> clientes = encontrados.stream().limit(LIMITE_CLIENTES)
                .map(c -> new ClienteFaltoso(c.clienteId(), c.nome(), c.telefone(), c.faltas(), c.realizados(),
                        c.pendentes(), Indicadores.fracao(c.faltas(), c.faltas() + c.realizados()), c.ultimaFalta()))
                .toList();
        return new FaltasRecorrentes(agora, unidadeId, filtros.de(), filtros.ate(), minimo, filtros.servicoId(),
                filtros.profissionalId(), limitado, clientes);
    }

    /** Faltas de um cliente que ja foi atendido (ou agendado) na filial. */
    @Transactional(readOnly = true)
    public FaltasDoCliente faltasDoCliente(long unidadeId, long clienteId, Filtros filtros) {
        Recorte recorte = recortar(unidadeId, filtros);
        String nome = consultas.nomeDoClienteNaFilial(clienteId, unidadeId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("cliente nao encontrado"));
        return new FaltasDoCliente(clienteId, nome, filtros.de(), filtros.ate(),
                consultas.faltasDoCliente(recorte, clienteId));
    }

    @Transactional(readOnly = true)
    public Retorno retorno(long unidadeId, Filtros filtros) {
        Recorte recorte = recortar(unidadeId, filtros);
        List<RetornoPorProfissional> linhas = consultas.retornoDepoisDaFalta(recorte);
        RetornoDepoisDaFalta total = linhas.stream().map(RetornoPorProfissional::retorno)
                .reduce(RetornoDepoisDaFalta.ZERO, RetornoDepoisDaFalta::somar);
        return new Retorno(clock.instant(), unidadeId, filtros.de(), filtros.ate(), total, linhas);
    }

    static int minimoFaltas(Integer pedido) {
        if (pedido == null) {
            return MINIMO_FALTAS_PADRAO;
        }
        if (pedido < MINIMO_FALTAS_PADRAO || pedido > MINIMO_FALTAS_MAXIMO) {
            throw new IllegalArgumentException("minimoFaltas deve ficar entre " + MINIMO_FALTAS_PADRAO
                    + " e " + MINIMO_FALTAS_MAXIMO);
        }
        return pedido;
    }

    /** Confere o acesso, o periodo e se os filtros sao da filial. */
    private Recorte recortar(long unidadeId, Filtros filtros) {
        UsuarioPrincipal sessao = atual.get();
        if (sessao.perfil() != PerfilUsuario.ADMINISTRADOR && sessao.perfil() != PerfilUsuario.RECEPCAO) {
            throw new AccessDeniedException("acesso negado");
        }
        if (sessao.unidadeId() == null || sessao.unidadeId() != unidadeId) {
            throw new RecursoNaoEncontradoException("filial nao encontrada");
        }
        var periodo = new PeriodoDoRelatorio(filtros.de(), filtros.ate());
        if (filtros.servicoId() != null && !consultas.servicoDaFilial(filtros.servicoId(), unidadeId)) {
            throw new RecursoNaoEncontradoException("servico nao encontrado");
        }
        if (filtros.profissionalId() != null && !consultas.profissionalDaFilial(filtros.profissionalId(), unidadeId)) {
            throw new RecursoNaoEncontradoException("profissional nao encontrado");
        }
        if (filtros.categoriaId() != null && !consultas.categoriaDaFilial(filtros.categoriaId(), unidadeId)) {
            throw new RecursoNaoEncontradoException("categoria nao encontrada");
        }
        return new Recorte(unidadeId, periodo, filtros.servicoId(), filtros.profissionalId(), filtros.categoriaId());
    }
}
