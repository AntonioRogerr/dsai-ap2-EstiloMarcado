package br.ufpa.dsai.estilomarcado.relatorio;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoRepository.RetornoPorProfissional;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoService.Retorno;

/** Contagens, taxa e planilha do retorno depois da falta, sem banco. */
class RetornoDepoisDaFaltaTest {

    @Test
    void semRetornoEOQueSobraDosClientes() {
        RetornoDepoisDaFalta linha = RetornoDepoisDaFalta.de(5, 2, 1);
        assertEquals(2, linha.semRetorno());
        assertEquals(new BigDecimal("0.4000"), linha.taxaRetorno());
    }

    @Test
    void reagendarNaoContaComoRetorno() {
        assertEquals(new BigDecimal("0.0000"), RetornoDepoisDaFalta.de(3, 0, 3).taxaRetorno());
        assertEquals(0, RetornoDepoisDaFalta.de(3, 0, 3).semRetorno());
    }

    @Test
    void semClientesATaxaENula() {
        assertNull(RetornoDepoisDaFalta.ZERO.taxaRetorno());
        assertEquals(0, RetornoDepoisDaFalta.ZERO.semRetorno());
    }

    @Test
    void somaRecalculaATaxa() {
        RetornoDepoisDaFalta soma = RetornoDepoisDaFalta.de(1, 1, 0).somar(RetornoDepoisDaFalta.de(3, 0, 1));
        assertEquals(RetornoDepoisDaFalta.de(4, 1, 1), soma);
        assertEquals(new BigDecimal("0.2500"), soma.taxaRetorno());
        assertEquals(soma, RetornoDepoisDaFalta.ZERO.somar(soma));
    }

    @Test
    void recusaContagensInconsistentes() {
        assertThrows(IllegalArgumentException.class, () -> RetornoDepoisDaFalta.de(2, 2, 1));
        assertThrows(IllegalArgumentException.class, () -> RetornoDepoisDaFalta.de(2, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> RetornoDepoisDaFalta.de(2, 0, -1));
    }

    @Test
    void planilhaDoRetornoTemUmaLinhaPorProfissionalETotal() {
        var retorno = new Retorno(Instant.EPOCH, 1, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31),
                RetornoDepoisDaFalta.de(3, 1, 1), List.of(
                        new RetornoPorProfissional(1, "Ana", RetornoDepoisDaFalta.de(2, 1, 0)),
                        new RetornoPorProfissional(2, "Bruno", RetornoDepoisDaFalta.de(1, 0, 1))));
        assertEquals(String.join("\r\n",
                "Profissional;Clientes que faltaram;Voltaram;Reagendaram;Sem retorno;Retorno (%)",
                "Ana;2;1;0;1;50,0",
                "Bruno;1;0;1;0;0,0",
                "Total;3;1;1;1;33,3") + "\r\n", ExportacaoDoRelatorio.planilha(retorno).texto());
    }

    @Test
    void retornoNaoUsaAPlanilhaDoRelatorio() {
        var erro = assertThrows(IllegalArgumentException.class,
                () -> ExportacaoDoRelatorio.planilha(null, ExportacaoDoRelatorio.Visao.RETORNO));
        assertEquals("RETORNO tem planilha propria", erro.getMessage());
        assertEquals("comparecimento-retorno-2026-10-01-a-2026-10-31.csv", ExportacaoDoRelatorio.nomeDoArquivo(
                ExportacaoDoRelatorio.Visao.RETORNO, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)));
    }
}
