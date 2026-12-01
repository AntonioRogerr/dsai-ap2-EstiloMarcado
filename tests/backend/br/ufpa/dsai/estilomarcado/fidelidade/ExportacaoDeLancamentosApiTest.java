package br.ufpa.dsai.estilomarcado.fidelidade;

import static br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.CREDITO;
import static br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.DEBITO;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Exportacao em CSV. A Joana tem o Corte de segunda, 05/10, as 10:00
 * registrado como realizado as 11:00 (20 pontos, validade de 30 dias).
 */
class ExportacaoDeLancamentosApiTest extends CenarioDeCarteira {

    static final String EXTRATO = BASE + "/carteiras/{cliente}/extrato.csv";
    static final String LANCAMENTOS = BASE + "/lancamentos.csv";

    long joana;

    @BeforeEach
    void montar() throws Exception {
        montarEstabelecimentos();
        publicarRegraDoCentro();
        validade(centro, 30);
        long atendimento = reserva(cliente("Joana"), SEGUNDA.atTime(10, 0));
        joana = clienteDo(atendimento);
        chegarEm(SEGUNDA.atTime(11, 0));
        registrar(atendimento, "REALIZADO");
    }

    @Test
    void extratoDoClienteEmCsvParaPlanilha() throws Exception {
        ajustar(joana, centro, DEBITO, 8);
        ResultActions resposta = extrato(centro.recepcao(), joana).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/csv;charset=UTF-8"))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"extrato-cliente-" + joana + ".csv\""))
                .andExpect(header().string("Cache-Control", "no-store"));
        String[] linhas = corpo(resposta).split("\r\n");
        assertEquals(3, linhas.length);
        assertTrue(linhas[0].startsWith("﻿Data;Cliente;Tipo"));
        assertEquals("05/10/2026 11:00;Joana;Crédito;Atendimento;20;20;Corte;05/10/2026 10:00;1;04/11/2026 11:00;;",
                linhas[1]);
        assertEquals("05/10/2026 11:00;Joana;Débito;Ajuste;-8;12;;;;;" + centro.admin().getNome()
                + ";ajuste de teste", linhas[2]);
    }

    @Test
    void clienteSemLancamentoSoTemOCabecalho() throws Exception {
        chegarEm(SEGUNDA.atTime(9, 0));
        long lia = clienteDo(id(reservar(cliente("Lia"), centro, centro.bruno(), SEGUNDA.atTime(10, 0))
                .andExpect(status().isCreated()).andReturn()));
        assertEquals(1, corpo(extrato(centro.admin(), lia).andExpect(status().isOk())).split("\r\n").length);
    }

    @Test
    void lancamentosDoPeriodoDeTodasAsCarteiras() throws Exception {
        long rita = clienteAvulso("Rita");
        ajustar(rita, centro, CREDITO, 5);
        ajustar(clienteAvulso("Bia"), norte, CREDITO, 9);
        ResultActions resposta = periodo(centro.admin(), SEGUNDA, SEGUNDA).andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"lancamentos-2026-10-05-a-2026-10-05.csv\""));
        String csv = corpo(resposta);
        assertEquals(3, csv.split("\r\n").length);
        assertTrue(csv.contains(";Joana;Crédito;"));
        assertTrue(csv.contains(";Rita;Crédito;Ajuste;5;5;"));
        assertFalse(csv.contains("Bia"));
        assertEquals(1, corpo(periodo(centro.admin(), SEGUNDA.plusDays(1), SEGUNDA.plusDays(2))).split("\r\n").length);
    }

    @Test
    void motivoComFormulaSaiProtegido() throws Exception {
        como(centro.admin(), org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                BASE + "/carteiras/{cliente}/ajustes", estabelecimento(centro), joana),
                "{\"tipo\": \"CREDITO\", \"pontos\": 1, \"motivo\": \"=HYPERLINK(1); x\"}")
                .andExpect(status().isCreated());
        assertTrue(corpo(extrato(centro.admin(), joana)).contains(";\"'=HYPERLINK(1); x\"\r\n"));
    }

    @Test
    void periodoInvalidoE400() throws Exception {
        periodo(centro.admin(), SEGUNDA, SEGUNDA.minusDays(1)).andExpect(status().isBadRequest());
        periodo(centro.admin(), SEGUNDA, SEGUNDA.plusDays(92)).andExpect(status().isBadRequest());
    }

    @Test
    void soAEquipeDoEstabelecimentoExporta() throws Exception {
        extrato(recepcaoDoCentroSul, joana).andExpect(status().isOk());
        extrato(centro.contaAna(), joana).andExpect(status().isForbidden());
        periodo(cliente("Lia"), SEGUNDA, SEGUNDA).andExpect(status().isForbidden());
        extrato(norte.admin(), joana).andExpect(status().isNotFound());
        periodo(norte.recepcao(), SEGUNDA, SEGUNDA).andExpect(status().isNotFound());
        extrato(centro.admin(), clienteAvulso("Nunca Atendido")).andExpect(status().isNotFound());
    }

    private ResultActions extrato(Usuario quem, long cliente) throws Exception {
        return como(quem, get(EXTRATO, estabelecimento(centro), cliente));
    }

    private ResultActions periodo(Usuario quem, LocalDate de, LocalDate ate) throws Exception {
        return como(quem, get(LANCAMENTOS, estabelecimento(centro)).param("de", de.toString())
                .param("ate", ate.toString()));
    }

    private static String corpo(ResultActions resposta) {
        return new String(resposta.andReturn().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
    }
}
