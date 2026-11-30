package br.ufpa.dsai.estilomarcado.catalogo;

import static br.ufpa.dsai.estilomarcado.catalogo.AcessoDeTeste.administradorDa;
import static br.ufpa.dsai.estilomarcado.catalogo.AcessoDeTeste.cliente;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.*;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;

import br.ufpa.dsai.estilomarcado.catalogo.foto.ImagensDeTeste;

/**
 * Envio, organizacao e conteudo das fotos de variacao contra um PostgreSQL
 * real, com as fotos numa pasta temporaria.
 */
@Testcontainers
@TestPropertySource(properties = "app.fotos.diretorio=${java.io.tmpdir}/estilo-marcado-fotos-teste")
class FotoVariacaoIntegrationTest extends ApiDoCatalogoTeste {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    long degrade;

    @BeforeEach
    void variacao() throws Exception {
        long corte = servicoAgendavel(centro, "Corte", null);
        degrade = idDe(enviar(post("/api/servicos/{id}/variacoes", corte), administradorDa(centro.getId()),
                "{\"nome\":\"Degrade\",\"preco\":50.00,\"duracaoMinutos\":40}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void administradorEnviaEOConteudoVoltaComoImagemDoTipoCertoECabecalhosSeguros() throws Exception {
        long foto = idDe(foto(ImagensDeTeste.png(640, 480), "Degrade baixo, vista lateral")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.capa").value(true))
                .andExpect(jsonPath("$.largura").value(640))
                .andExpect(jsonPath("$.tipoConteudo").value("image/png"))
                .andExpect(jsonPath("$.url", matchesPattern("/api/fotos/\\d+/conteudo")))
                .andReturn().getResponse().getContentAsString());

        byte[] servida = mvc.perform(get("/api/fotos/{id}/conteudo", foto).with(cliente()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", "inline"))
                .andExpect(header().string("Cache-Control", containsString("public")))
                .andExpect(header().exists("ETag"))
                .andReturn().getResponse().getContentAsByteArray();
        assertEquals(480, ImageIO.read(new ByteArrayInputStream(servida)).getHeight());

        foto(ImagensDeTeste.jpeg(300, 300), "Degrade, vista de tras").andExpect(jsonPath("$.capa").value(false))
                .andExpect(jsonPath("$.ordem").value(1));
    }

    @Test
    void fotoGrandeTemMiniaturaDe400PxEAPequenaUsaAPropriaOriginal() throws Exception {
        long grande = idDe(foto(ImagensDeTeste.png(1200, 800), "Foto grande")
                .andExpect(jsonPath("$.urlMiniatura", matchesPattern("/api/fotos/\\d+/miniatura")))
                .andReturn().getResponse().getContentAsString());
        long pequena = idDe(foto(ImagensDeTeste.png(300, 200), "Foto pequena").andReturn().getResponse()
                .getContentAsString());

        assertArrayEquals(new int[] {400, 267}, dimensoes("/api/fotos/{id}/miniatura", grande));
        assertArrayEquals(new int[] {1200, 800}, dimensoes("/api/fotos/{id}/conteudo", grande));
        assertArrayEquals(new int[] {300, 200}, dimensoes("/api/fotos/{id}/miniatura", pequena));
        mvc.perform(get("/api/fotos/{id}/miniatura", grande).with(cliente()))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", containsString("public")));
    }

    @Test
    void miniaturaSegueAsRegrasDoConteudo() throws Exception {
        long foto = idDe(foto(ImagensDeTeste.png(1200, 800), "Foto grande").andReturn().getResponse()
                .getContentAsString());
        String etag = mvc.perform(get("/api/fotos/{id}/miniatura", foto).with(cliente()))
                .andReturn().getResponse().getHeader("ETag");
        assertNotEquals(etag, mvc.perform(get("/api/fotos/{id}/conteudo", foto).with(cliente()))
                .andReturn().getResponse().getHeader("ETag"));
        mvc.perform(get("/api/fotos/{id}/miniatura", foto).with(cliente()).header("If-None-Match", etag))
                .andExpect(status().isNotModified());

        mvc.perform(patch("/api/variacoes/{id}/desativar", degrade).with(administradorDa(centro.getId())).with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/fotos/{id}/miniatura", foto).with(cliente())).andExpect(status().isNotFound());
        mvc.perform(delete("/api/fotos/{id}", foto).with(administradorDa(centro.getId())).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/fotos/{id}/miniatura", foto).with(administradorDa(centro.getId())))
                .andExpect(status().isNotFound());
    }

    @Test
    void navegadorComAVersaoAtualRecebe304SemCorpo() throws Exception {
        long foto = idDe(foto(ImagensDeTeste.png(300, 300), "Vista frontal").andReturn().getResponse()
                .getContentAsString());
        String etag = mvc.perform(get("/api/fotos/{id}/conteudo", foto).with(cliente()))
                .andReturn().getResponse().getHeader("ETag");

        mvc.perform(get("/api/fotos/{id}/conteudo", foto).with(cliente()).header("If-None-Match", etag))
                .andExpect(status().isNotModified())
                .andExpect(content().bytes(new byte[0]));
    }

    @Test
    void exifComLocalizacaoNaoChegaAoPublico() throws Exception {
        byte[] jpeg = ImagensDeTeste.jpeg(400, 400);
        byte[] exif = "Exif\0\0GPS -1.4558 -48.5039".getBytes(StandardCharsets.ISO_8859_1);
        byte[] comExif = new byte[jpeg.length + exif.length + 4];
        System.arraycopy(jpeg, 0, comExif, 0, 2);
        comExif[2] = (byte) 0xFF;
        comExif[3] = (byte) 0xE1;
        comExif[4] = (byte) ((exif.length + 2) >> 8);
        comExif[5] = (byte) (exif.length + 2);
        System.arraycopy(exif, 0, comExif, 6, exif.length);
        System.arraycopy(jpeg, 2, comExif, 6 + exif.length, jpeg.length - 2);

        long foto = idDe(foto(comExif, "Foto com localizacao").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        byte[] servida = mvc.perform(get("/api/fotos/{id}/conteudo", foto).with(cliente()))
                .andReturn().getResponse().getContentAsByteArray();

        assertFalse(new String(servida, StandardCharsets.ISO_8859_1).contains("GPS -1.4558"));
    }

    @Test
    void uploadInvalidoResponde400SemCriarFoto() throws Exception {
        foto("<html>foto</html>".getBytes(StandardCharsets.UTF_8), "Foto do corte").andExpect(status().isBadRequest());
        foto(ImagensDeTeste.imagem("gif", 300, 300, java.awt.image.BufferedImage.TYPE_INT_RGB), "Foto do corte")
                .andExpect(status().isBadRequest());
        foto(ImagensDeTeste.png(100, 300), "Foto do corte").andExpect(status().isBadRequest());
        foto(new byte[0], "Foto do corte").andExpect(status().isBadRequest());
        foto(ImagensDeTeste.png(300, 300), " a ").andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/variacoes/{id}/fotos", degrade)
                        .file(new MockMultipartFile("arquivo", "foto.png", "image/png", ImagensDeTeste.png(300, 300)))
                        .with(administradorDa(centro.getId())).with(csrf()))
                .andExpect(status().isBadRequest());

        listarComoAdmin().andExpect(jsonPath("$").value(empty()));
    }

    @Test
    void arquivoAcimaDe2MbERecusadoComMensagemClara() throws Exception {
        // O MockMvc nao aplica o limite do multipart do servlet; aqui quem barra e o validador.
        foto(new byte[2_621_440], "Foto grande demais")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem", containsString("2 MB")));
    }

    @Test
    void nonaFotoDaVariacaoResponde422() throws Exception {
        for (int i = 0; i < 8; i++) {
            foto(ImagensDeTeste.png(200 + i, 200), "Foto " + i).andExpect(status().isCreated());
        }
        foto(ImagensDeTeste.png(300, 300), "Foto demais").andExpect(status().isUnprocessableEntity());
        listarComoAdmin().andExpect(jsonPath("$.length()").value(8));
    }

    @Test
    void trocarACapaEApagarAAtualPromoveAProximaEApagaOConteudo() throws Exception {
        long primeira = idDe(foto(ImagensDeTeste.png(300, 300), "Primeira").andReturn().getResponse()
                .getContentAsString());
        long segunda = idDe(foto(ImagensDeTeste.png(300, 300), "Segunda").andReturn().getResponse()
                .getContentAsString());
        long terceira = idDe(foto(ImagensDeTeste.png(300, 300), "Terceira").andReturn().getResponse()
                .getContentAsString());

        mvc.perform(patch("/api/fotos/{id}/capa", terceira).with(administradorDa(centro.getId())).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.capa").value(true));
        enviar(put("/api/fotos/{id}", primeira), administradorDa(centro.getId()),
                "{\"textoAlternativo\":\"Primeira, agora no fim\",\"ordem\":5}").andExpect(status().isOk());
        listarComoAdmin()
                .andExpect(jsonPath("$[*].id", contains((int) segunda, (int) terceira, (int) primeira)))
                .andExpect(jsonPath("$[?(@.capa == true)].id", contains((int) terceira)))
                .andExpect(jsonPath("$[2].textoAlternativo").value("Primeira, agora no fim"));

        mvc.perform(delete("/api/fotos/{id}", terceira).with(administradorDa(centro.getId())).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/fotos/{id}/conteudo", terceira).with(cliente())).andExpect(status().isNotFound());
        // A capa apagada passa para a primeira foto pela ordem.
        listarComoAdmin()
                .andExpect(jsonPath("$[*].id", contains((int) segunda, (int) primeira)))
                .andExpect(jsonPath("$[?(@.capa == true)].id", contains((int) segunda)));
    }

    @Test
    void doisDeletesSimultaneosDaMesmaFotoRespondem204E404NuncaErro() throws Exception {
        for (int rodada = 0; rodada < 3; rodada++) {
            long foto = idDe(foto(ImagensDeTeste.png(300, 300), "Rodada " + rodada).andReturn().getResponse()
                    .getContentAsString());

            List<Integer> respostas = simultaneos(() -> apagar(foto), () -> apagar(foto));

            assertEquals(List.of(204, 404), respostas.stream().sorted().toList(), "rodada " + rodada);
        }
    }

    @Test
    void apagarACapaEOutraFotoAoMesmoTempoDeixaAVariacaoComCapa() throws Exception {
        for (int rodada = 0; rodada < 3; rodada++) {
            long capa = idDe(foto(ImagensDeTeste.png(300, 300), "Capa " + rodada).andReturn().getResponse()
                    .getContentAsString());
            long segunda = idDe(foto(ImagensDeTeste.png(300, 300), "Segunda " + rodada).andReturn().getResponse()
                    .getContentAsString());
            long terceira = idDe(foto(ImagensDeTeste.png(300, 300), "Terceira " + rodada).andReturn().getResponse()
                    .getContentAsString());

            assertEquals(List.of(204, 204), simultaneos(() -> apagar(capa), () -> apagar(segunda)));

            listarComoAdmin()
                    .andExpect(jsonPath("$[*].id", contains((int) terceira)))
                    .andExpect(jsonPath("$[0].capa").value(true));
            apagar(terceira);
        }
    }

    @Test
    void variacaoInativaEscondeAsFotosDoPublicoMasNaoDoAdministrador() throws Exception {
        long foto = idDe(foto(ImagensDeTeste.png(300, 300), "Vista frontal").andReturn().getResponse()
                .getContentAsString());
        mvc.perform(patch("/api/variacoes/{id}/desativar", degrade).with(administradorDa(centro.getId())).with(csrf()))
                .andExpect(status().isOk());

        mvc.perform(get("/api/variacoes/{id}/fotos", degrade).with(cliente())).andExpect(status().isNotFound());
        mvc.perform(get("/api/fotos/{id}/conteudo", foto).with(cliente())).andExpect(status().isNotFound());
        mvc.perform(get("/api/fotos/{id}/conteudo", foto).with(administradorDa(centro.getId())))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")));
        listarComoAdmin().andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void soOAdministradorDaFilialDaVariacaoEnviaEOrganiza() throws Exception {
        long foto = idDe(foto(ImagensDeTeste.png(300, 300), "Vista frontal").andReturn().getResponse()
                .getContentAsString());

        mvc.perform(multipart("/api/variacoes/{id}/fotos", degrade).file(arquivo(ImagensDeTeste.png(300, 300)))
                        .param("textoAlternativo", "Sem login").with(csrf()))
                .andExpect(status().isUnauthorized());
        for (RequestPostProcessor semPermissao : List.of(cliente(), administradorDa(norte.getId()))) {
            mvc.perform(multipart("/api/variacoes/{id}/fotos", degrade).file(arquivo(ImagensDeTeste.png(300, 300)))
                            .param("textoAlternativo", "Sem permissao").with(semPermissao).with(csrf()))
                    .andExpect(status().isForbidden());
            enviar(put("/api/fotos/{id}", foto), semPermissao, "{\"textoAlternativo\":\"Trocado\",\"ordem\":3}")
                    .andExpect(status().isForbidden());
            mvc.perform(patch("/api/fotos/{id}/capa", foto).with(semPermissao).with(csrf()))
                    .andExpect(status().isForbidden());
            mvc.perform(delete("/api/fotos/{id}", foto).with(semPermissao).with(csrf()))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/variacoes/{id}/fotos", degrade).param("somenteVisiveis", "false").with(semPermissao))
                    .andExpect(status().isForbidden());
        }
        listarComoAdmin().andExpect(jsonPath("$[0].textoAlternativo").value("Vista frontal"));
    }

    @Test
    void visitanteSemLoginVeAsFotosEOConteudoMasNaoAsDoAdministrador() throws Exception {
        long foto = idDe(foto(ImagensDeTeste.png(300, 300), "Vista frontal").andReturn().getResponse()
                .getContentAsString());

        mvc.perform(get("/api/variacoes/{id}/fotos", degrade))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(foto));
        mvc.perform(get("/api/fotos/{id}/conteudo", foto))
                .andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mvc.perform(get("/api/fotos/{id}/miniatura", foto))
                .andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mvc.perform(get("/api/variacoes/{id}/fotos", degrade).param("somenteVisiveis", "false"))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/fotos/{id}", foto).with(csrf())).andExpect(status().isUnauthorized());
    }

    @Test
    void fotoOuVariacaoInexistenteResponde404() throws Exception {
        mvc.perform(multipart("/api/variacoes/{id}/fotos", 999_999).file(arquivo(ImagensDeTeste.png(300, 300)))
                        .param("textoAlternativo", "Foto").with(administradorDa(centro.getId())).with(csrf()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/fotos/{id}/conteudo", 999_999).with(cliente())).andExpect(status().isNotFound());
    }

    private ResultActions foto(byte[] bytes, String textoAlternativo) throws Exception {
        return mvc.perform(multipart("/api/variacoes/{id}/fotos", degrade).file(arquivo(bytes))
                .param("textoAlternativo", textoAlternativo).with(administradorDa(centro.getId())).with(csrf()));
    }

    private int apagar(long foto) throws Exception {
        return mvc.perform(delete("/api/fotos/{id}", foto).with(administradorDa(centro.getId())).with(csrf()))
                .andReturn().getResponse().getStatus();
    }

    /** Solta as requisicoes juntas, cada uma na propria thread, e devolve os status na ordem dada. */
    @SafeVarargs
    private static List<Integer> simultaneos(Callable<Integer>... requisicoes) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(requisicoes.length);
        try {
            CountDownLatch largada = new CountDownLatch(1);
            List<Future<Integer>> pendentes = new ArrayList<>();
            for (Callable<Integer> requisicao : requisicoes) {
                pendentes.add(executor.submit(() -> {
                    largada.await();
                    return requisicao.call();
                }));
            }
            largada.countDown();
            List<Integer> status = new ArrayList<>();
            for (Future<Integer> pendente : pendentes) {
                status.add(pendente.get(60, TimeUnit.SECONDS));
            }
            return status;
        } finally {
            executor.shutdownNow();
        }
    }

    private int[] dimensoes(String rota, long foto) throws Exception {
        byte[] bytes = mvc.perform(get(rota, foto).with(cliente())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        var imagem = ImageIO.read(new ByteArrayInputStream(bytes));
        return new int[] {imagem.getWidth(), imagem.getHeight()};
    }

    private ResultActions listarComoAdmin() throws Exception {
        return mvc.perform(get("/api/variacoes/{id}/fotos", degrade).param("somenteVisiveis", "false")
                .with(administradorDa(centro.getId()))).andExpect(status().isOk());
    }

    /** O nome e o tipo informados pelo navegador sao ignorados; vao sempre como foto.jpg. */
    private static MockMultipartFile arquivo(byte[] bytes) {
        return new MockMultipartFile("arquivo", "foto.jpg", "image/jpeg", bytes);
    }
}
