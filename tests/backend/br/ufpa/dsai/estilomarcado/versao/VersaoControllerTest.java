package br.ufpa.dsai.estilomarcado.versao;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class VersaoControllerTest {

    @Test
    void devolveVersaoSemCache() throws Exception {
        VersaoService service = mock(VersaoService.class);
        when(service.atual()).thenReturn(
                new VersaoService.Versao("efa50b9c2b1d", "2026-11-28T15:04:05Z", "18"));
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new VersaoController(service)).build();

        mockMvc.perform(get("/api/versao"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.commit").value("efa50b9c2b1d"))
                .andExpect(jsonPath("$.dataBuild").value("2026-11-28T15:04:05Z"))
                .andExpect(jsonPath("$.versaoSchema").value("18"));
    }

    @Test
    void camposAusentesSaemComoNulos() throws Exception {
        VersaoService service = mock(VersaoService.class);
        when(service.atual()).thenReturn(new VersaoService.Versao("desconhecido", null, null));
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new VersaoController(service)).build();

        mockMvc.perform(get("/api/versao"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commit").value("desconhecido"))
                .andExpect(jsonPath("$.dataBuild").isEmpty())
                .andExpect(jsonPath("$.versaoSchema").isEmpty());
    }
}
