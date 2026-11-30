package br.ufpa.dsai.estilomarcado.relatorio;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/** Download do CSV pela API, sobre a fixture de {@link CenarioDeRelatorio}. */
class ExportacaoCsvApiTest extends CenarioDeRelatorio {

    @BeforeEach
    void montar() throws Exception {
        montarFixture();
    }

    @Test
    void porProfissionalVemComoAnexoCsvComBom() throws Exception {
        byte[] arquivo = como(centro.recepcao(), exportacao("PROFISSIONAL")).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/csv;charset=UTF-8"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"comparecimento-profissional-2026-10-01-a-2026-10-31.csv\""))
                .andReturn().getResponse().getContentAsByteArray();
        assertArrayEquals(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF}, Arrays.copyOf(arquivo, 3));
        String[] linhas = texto(arquivo).split("\r\n");
        assertEquals(4, linhas.length);
        assertEquals("Ana Centro;3;2;0;1;0;60,0;40,0;100,0", linhas[1]);
        assertEquals("Bruno Centro;1;2;1;0;1;33,3;66,7;75,0", linhas[2]);
        assertEquals("Total;4;4;1;1;1;50,0;50,0;88,9", linhas[3]);
    }

    @Test
    void porPeriodoSemanalTemUmaLinhaPorSemana() throws Exception {
        String csv = csv(centro.admin(), exportacao("periodo").param("agrupamento", "SEMANA"));
        String[] linhas = csv.split("\r\n");
        assertEquals(7, linhas.length);
        assertEquals("01/10/2026;04/10/2026;0;0;0;0;0;;;", linhas[1]);
        assertEquals("05/10/2026;11/10/2026;4;3;0;0;1;57,1;42,9;100,0", linhas[2]);
        assertTrue(linhas[6].startsWith("Total;;"));
    }

    @Test
    void porServicoRespeitaOFiltroDeProfissional() throws Exception {
        String csv = csv(centro.admin(), exportacao("SERVICO").param("profissionalId", centro.bruno().getId().toString()));
        assertEquals(String.join("\r\n",
                "Serviço;Realizados;Faltas;Pendentes de registro;Futuros;Cancelados;Comparecimento (%);Faltas (%);"
                        + "Cobertura do registro (%)",
                "Barba;1;0;1;0;0;100,0;0,0;50,0",
                "Corte;0;2;0;0;1;0,0;100,0;100,0",
                "Total;1;2;1;0;1;33,3;66,7;75,0") + "\r\n", csv);
    }

    @Test
    void porHorarioEPorDiaDaSemanaViramPlanilhas() throws Exception {
        String[] horarios = csv(centro.admin(), exportacao("HORARIO")).split("\r\n");
        assertEquals(4, horarios.length);
        assertEquals("09h;2;3;1;1;0;40,0;60,0;83,3", horarios[1]);
        assertEquals("10h;2;1;0;0;1;66,7;33,3;100,0", horarios[2]);
        String[] dias = csv(centro.admin(), exportacao("dia-da-semana")).split("\r\n");
        assertEquals(9, dias.length);
        assertEquals("Segunda;2;3;1;1;0;40,0;60,0;83,3", dias[1]);
        assertEquals("Domingo;0;0;0;0;0;;;", dias[7]);
    }

    @Test
    void faltasRecorrentesTrazemTelefoneEUltimaFalta() throws Exception {
        String csv = csv(centro.recepcao(), exportacao("FALTAS_RECORRENTES"));
        assertEquals("Joana;91988887777;3;1;0;75,0;12/10/2026 09:00", csv.split("\r\n")[1]);
        String comMinimoAlto = csv(centro.recepcao(), exportacao("faltas-recorrentes").param("minimoFaltas", "5"));
        assertEquals(1, comMinimoAlto.split("\r\n").length);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PROFISSIONAL", "FALTAS_RECORRENTES"})
    void exportacaoTemAsMesmasPermissoes(String visao) throws Exception {
        como(centro.contaAna(), exportacao(visao)).andExpect(status().isForbidden());
        como(joana, exportacao(visao)).andExpect(status().isForbidden());
        como(norte.admin(), exportacao(visao)).andExpect(status().isNotFound());
        mvc.perform(exportacao(visao)).andExpect(status().isUnauthorized());
    }

    @Test
    void visaoAusenteOuInvalida400() throws Exception {
        como(centro.admin(), get("/api/unidades/{u}/relatorios/comparecimento/exportacao", centro.unidade().getId())
                .param("de", "2026-10-01").param("ate", "2026-10-31")).andExpect(status().isBadRequest());
        como(centro.admin(), exportacao("CLIENTES")).andExpect(status().isBadRequest());
        como(centro.admin(), get("/api/unidades/{u}/relatorios/comparecimento/exportacao", centro.unidade().getId())
                .param("visao", "SERVICO").param("de", "2026-10-31").param("ate", "2026-10-01"))
                .andExpect(status().isBadRequest());
    }

    private String csv(Usuario quem, MockHttpServletRequestBuilder consulta) throws Exception {
        byte[] arquivo = como(quem, consulta).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsByteArray();
        return texto(arquivo);
    }

    private static String texto(byte[] arquivo) {
        return new String(arquivo, 3, arquivo.length - 3, StandardCharsets.UTF_8);
    }

    private MockHttpServletRequestBuilder exportacao(String visao) {
        return get("/api/unidades/{u}/relatorios/comparecimento/exportacao", centro.unidade().getId())
                .param("visao", visao).param("de", "2026-10-01").param("ate", "2026-10-31");
    }
}
