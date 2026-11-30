package br.ufpa.dsai.estilomarcado.relatorio;

import java.time.LocalDate;
import java.util.Locale;
import java.util.stream.Stream;

import br.ufpa.dsai.estilomarcado.relatorio.MontagemDoRelatorio.Linha;
import br.ufpa.dsai.estilomarcado.relatorio.MontagemDoRelatorio.LinhaDoPeriodo;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoService.ClienteFaltoso;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoService.FaltasRecorrentes;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoRepository.RetornoPorProfissional;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoService.Relatorio;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoService.Retorno;

/** Converte cada visao do relatorio de comparecimento numa planilha CSV. */
public final class ExportacaoDoRelatorio {

    /** Visao exportada; cada arquivo tem uma so. */
    public enum Visao {
        PROFISSIONAL, SERVICO, CATEGORIA, PERIODO, DIA_DA_SEMANA, HORARIO, FALTAS_RECORRENTES, RETORNO;

        private static final String OPCOES = "PROFISSIONAL, SERVICO, CATEGORIA, PERIODO, DIA_DA_SEMANA, HORARIO, FALTAS_RECORRENTES ou RETORNO";

        public static Visao doParametro(String valor) {
            if (valor == null || valor.isBlank()) {
                throw new IllegalArgumentException("informe a visao: " + OPCOES);
            }
            try {
                return valueOf(valor.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(
                        "visao invalida: use " + OPCOES);
            }
        }

        String noArquivo() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }
    }

    private static final String[] COLUNAS_DOS_INDICADORES = {"Realizados", "Faltas", "Pendentes de registro",
            "Futuros", "Cancelados", "Comparecimento (%)", "Faltas (%)", "Cobertura do registro (%)"};

    private ExportacaoDoRelatorio() {
    }

    /** Nome do arquivo baixado: {@code comparecimento-<visao>-<de>-a-<ate>.csv}. */
    public static String nomeDoArquivo(Visao visao, LocalDate de, LocalDate ate) {
        return "comparecimento-" + visao.noArquivo() + "-" + de + "-a-" + ate + ".csv";
    }

    /** Planilha das visoes por profissional, servico ou periodo, com a linha de total no fim. */
    public static PlanilhaCsv planilha(Relatorio relatorio, Visao visao) {
        return switch (visao) {
            case PROFISSIONAL -> porItem("Profissional", relatorio, relatorio.porProfissional().stream());
            case SERVICO -> porItem("Serviço", relatorio, relatorio.porServico().stream());
            case CATEGORIA -> porItem("Categoria", relatorio, relatorio.porCategoria().stream());
            case PERIODO -> porPeriodo(relatorio);
            case DIA_DA_SEMANA -> porItem("Dia da semana", relatorio, relatorio.porDiaDaSemana().stream());
            case HORARIO -> porItem("Horário", relatorio, relatorio.porHorario().stream());
            case FALTAS_RECORRENTES, RETORNO -> throw new IllegalArgumentException(visao + " tem planilha propria");
        };
    }

    public static PlanilhaCsv planilha(FaltasRecorrentes faltas) {
        var planilha = new PlanilhaCsv("Cliente", "Telefone", "Faltas", "Realizados", "Pendentes de registro",
                "Faltas (%)", "Última falta");
        for (ClienteFaltoso cliente : faltas.clientes()) {
            planilha.linha(cliente.nome(), cliente.telefone(), cliente.faltas(), cliente.realizados(),
                    cliente.pendentes(), PlanilhaCsv.percentual(cliente.taxaFaltas()), cliente.ultimaFalta());
        }
        return planilha;
    }

    /** Retorno por profissional da ultima falta, com a linha de total no fim. */
    public static PlanilhaCsv planilha(Retorno retorno) {
        var planilha = new PlanilhaCsv("Profissional", "Clientes que faltaram", "Voltaram", "Reagendaram",
                "Sem retorno", "Retorno (%)");
        for (RetornoPorProfissional linha : retorno.porProfissional()) {
            planilha.linha(celulas(linha.retorno(), linha.nome()));
        }
        return planilha.linha(celulas(retorno.total(), "Total"));
    }

    private static Object[] celulas(RetornoDepoisDaFalta r, String nome) {
        return new Object[] {nome, r.clientes(), r.voltaram(), r.reagendaram(), r.semRetorno(),
                PlanilhaCsv.percentual(r.taxaRetorno())};
    }

    private static PlanilhaCsv porItem(String titulo, Relatorio relatorio, Stream<Linha> linhas) {
        var planilha = new PlanilhaCsv(cabecalho(titulo));
        linhas.forEach(linha -> planilha.linha(celulas(linha.indicadores(), linha.nome())));
        return planilha.linha(celulas(relatorio.total(), "Total"));
    }

    private static PlanilhaCsv porPeriodo(Relatorio relatorio) {
        var planilha = new PlanilhaCsv(cabecalho("Início", "Fim"));
        for (LinhaDoPeriodo faixa : relatorio.porPeriodo()) {
            planilha.linha(celulas(faixa.indicadores(), faixa.inicio(), faixa.fim()));
        }
        return planilha.linha(celulas(relatorio.total(), "Total", null));
    }

    private static String[] cabecalho(String... chave) {
        return Stream.concat(Stream.of(chave), Stream.of(COLUNAS_DOS_INDICADORES)).toArray(String[]::new);
    }

    private static Object[] celulas(Indicadores i, Object... chave) {
        Object[] valores = {i.realizados(), i.faltas(), i.pendentes(), i.futuros(), i.cancelados(),
                PlanilhaCsv.percentual(i.taxaComparecimento()), PlanilhaCsv.percentual(i.taxaFaltas()),
                PlanilhaCsv.percentual(i.coberturaRegistro())};
        return Stream.concat(Stream.of(chave), Stream.of(valores)).toArray();
    }
}
