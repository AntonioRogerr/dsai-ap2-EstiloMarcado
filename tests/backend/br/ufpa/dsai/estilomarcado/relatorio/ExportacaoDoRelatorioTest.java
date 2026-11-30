package br.ufpa.dsai.estilomarcado.relatorio;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.relatorio.ExportacaoDoRelatorio.Visao;
import br.ufpa.dsai.estilomarcado.relatorio.MontagemDoRelatorio.Linha;
import br.ufpa.dsai.estilomarcado.relatorio.MontagemDoRelatorio.LinhaDoPeriodo;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoService.ClienteFaltoso;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoService.FaltasRecorrentes;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoService.Relatorio;

/** Conteudo das planilhas de cada visao, sem banco. */
class ExportacaoDoRelatorioTest {

    private static final LocalDate DE = LocalDate.of(2026, 10, 5);
    private static final LocalDate ATE = LocalDate.of(2026, 10, 6);
    private static final String COLUNAS = "Realizados;Faltas;Pendentes de registro;Futuros;Cancelados;"
            + "Comparecimento (%);Faltas (%);Cobertura do registro (%)";

    private final Indicadores ana = Indicadores.de(3, 1, 0, 2, 1);
    private final Indicadores bruno = Indicadores.de(0, 0, 2, 0, 0);
    private final Relatorio relatorio = new Relatorio(Instant.EPOCH, 1, "America/Sao_Paulo", DE, ATE,
            Agrupamento.DIA, null, null, ana.somar(bruno),
            List.of(new Linha(1, "Ana", ana), new Linha(2, "Bruno", bruno)),
            List.of(new Linha(10, "Corte; degradê", ana.somar(bruno))),
            List.of(new LinhaDoPeriodo(DE, DE, ana), new LinhaDoPeriodo(ATE, ATE, bruno)),
            List.of(new Linha(1, "Segunda", ana), new Linha(2, "Terça", bruno)),
            List.of(new Linha(9, "09h", ana.somar(bruno))), null, null,
            List.of(new Linha(3, "Cabelo", ana), new Linha(0, "Sem categoria", bruno)), List.of());

    @Test
    void porProfissionalTemUmaLinhaPorProfissionalETotal() {
        assertEquals(String.join("\r\n",
                "Profissional;" + COLUNAS,
                "Ana;3;1;0;2;1;75,0;25,0;100,0",
                "Bruno;0;0;2;0;0;;;0,0",
                "Total;3;1;2;2;1;75,0;25,0;66,7") + "\r\n",
                ExportacaoDoRelatorio.planilha(relatorio, Visao.PROFISSIONAL).texto());
    }

    @Test
    void porServicoEscapaONomeComSeparador() {
        String[] linhas = ExportacaoDoRelatorio.planilha(relatorio, Visao.SERVICO).texto().split("\r\n");
        assertEquals("Serviço;" + COLUNAS, linhas[0]);
        assertEquals("\"Corte; degradê\";3;1;2;2;1;75,0;25,0;66,7", linhas[1]);
        assertEquals(3, linhas.length);
    }

    @Test
    void porPeriodoTemInicioEFimEmDatasBrasileiras() {
        String[] linhas = ExportacaoDoRelatorio.planilha(relatorio, Visao.PERIODO).texto().split("\r\n");
        assertEquals("Início;Fim;" + COLUNAS, linhas[0]);
        assertEquals("05/10/2026;05/10/2026;3;1;0;2;1;75,0;25,0;100,0", linhas[1]);
        assertEquals("06/10/2026;06/10/2026;0;0;2;0;0;;;0,0", linhas[2]);
        assertEquals("Total;;3;1;2;2;1;75,0;25,0;66,7", linhas[3]);
    }

    @Test
    void porDiaDaSemanaEPorHorarioUsamAMesmaPlanilhaDosItens() {
        String[] dias = ExportacaoDoRelatorio.planilha(relatorio, Visao.DIA_DA_SEMANA).texto().split("\r\n");
        assertEquals("Dia da semana;" + COLUNAS, dias[0]);
        assertEquals("Terça;0;0;2;0;0;;;0,0", dias[2]);
        String[] horarios = ExportacaoDoRelatorio.planilha(relatorio, Visao.HORARIO).texto().split("\r\n");
        assertEquals("Horário;" + COLUNAS, horarios[0]);
        assertEquals("09h;3;1;2;2;1;75,0;25,0;66,7", horarios[1]);
        assertEquals("Total;3;1;2;2;1;75,0;25,0;66,7", horarios[2]);
    }

    @Test
    void porCategoriaUsaAPlanilhaDosItens() {
        String[] linhas = ExportacaoDoRelatorio.planilha(relatorio, Visao.CATEGORIA).texto().split("\r\n");
        assertEquals("Categoria;" + COLUNAS, linhas[0]);
        assertEquals("Cabelo;3;1;0;2;1;75,0;25,0;100,0", linhas[1]);
        assertEquals("Sem categoria;0;0;2;0;0;;;0,0", linhas[2]);
        assertEquals(Visao.CATEGORIA, Visao.doParametro("categoria"));
    }

    @Test
    void faltasRecorrentesNeutralizamFormulaNoNome() {
        var faltas = new FaltasRecorrentes(Instant.EPOCH, 1, DE, ATE, 2, null, null, false, List.of(
                new ClienteFaltoso(7, "=HYPERLINK(1)", null, 3, 1, 0, new BigDecimal("0.7500"),
                        LocalDateTime.of(2026, 10, 6, 9, 30)),
                new ClienteFaltoso(8, "Rita", "91999990000", 2, 0, 1, new BigDecimal("1.0000"),
                        LocalDateTime.of(2026, 10, 5, 14, 0))));
        assertEquals(String.join("\r\n",
                "Cliente;Telefone;Faltas;Realizados;Pendentes de registro;Faltas (%);Última falta",
                "'=HYPERLINK(1);;3;1;0;75,0;06/10/2026 09:30",
                "Rita;91999990000;2;0;1;100,0;05/10/2026 14:00") + "\r\n",
                ExportacaoDoRelatorio.planilha(faltas).texto());
    }

    @Test
    void faltasRecorrentesSemClientesTemSoCabecalho() {
        var vazia = new FaltasRecorrentes(Instant.EPOCH, 1, DE, ATE, 2, null, null, false, List.of());
        assertEquals(1, ExportacaoDoRelatorio.planilha(vazia).texto().split("\r\n").length);
    }

    @Test
    void faltasRecorrentesNaoUsamAPlanilhaDoRelatorio() {
        assertThrows(IllegalArgumentException.class,
                () -> ExportacaoDoRelatorio.planilha(relatorio, Visao.FALTAS_RECORRENTES));
    }

    @Test
    void nomeDoArquivoTemAVisaoEOPeriodo() {
        assertEquals("comparecimento-faltas-recorrentes-2026-10-05-a-2026-10-06.csv",
                ExportacaoDoRelatorio.nomeDoArquivo(Visao.FALTAS_RECORRENTES, DE, ATE));
        assertEquals("comparecimento-profissional-2026-10-05-a-2026-10-06.csv",
                ExportacaoDoRelatorio.nomeDoArquivo(Visao.PROFISSIONAL, DE, ATE));
    }

    @Test
    void visaoAceitaCaixaEHifen() {
        assertEquals(Visao.FALTAS_RECORRENTES, Visao.doParametro("faltas-recorrentes"));
        assertEquals(Visao.SERVICO, Visao.doParametro(" servico "));
        assertEquals(Visao.DIA_DA_SEMANA, Visao.doParametro("dia-da-semana"));
        assertEquals("comparecimento-dia-da-semana-2026-10-05-a-2026-10-06.csv",
                ExportacaoDoRelatorio.nomeDoArquivo(Visao.DIA_DA_SEMANA, DE, ATE));
        assertThrows(IllegalArgumentException.class, () -> Visao.doParametro(null));
        assertThrows(IllegalArgumentException.class, () -> Visao.doParametro("CLIENTE"));
    }
}
