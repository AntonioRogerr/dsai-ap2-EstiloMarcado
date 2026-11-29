package br.ufpa.dsai.estilomarcado.catalogo.foto;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import br.ufpa.dsai.estilomarcado.autenticacao.security.UsuarioAtual;
import br.ufpa.dsai.estilomarcado.catalogo.foto.FotoVariacaoService.ConteudoDeFoto;
import jakarta.validation.Valid;

/**
 * Fotos das variacoes. Enviar e organizar exigem o administrador da filial da
 * variacao; listar e baixar o conteudo sao publicos para variacao visivel.
 */
@RestController
@RequestMapping("/api")
public class FotoVariacaoController {

    private static final Duration CACHE_PUBLICO = Duration.ofDays(1);

    private final FotoVariacaoService fotos;
    private final UsuarioAtual usuarioAtual;

    public FotoVariacaoController(FotoVariacaoService fotos, UsuarioAtual usuarioAtual) {
        this.fotos = fotos;
        this.usuarioAtual = usuarioAtual;
    }

    @PostMapping(path = "/variacoes/{variacaoId}/fotos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public FotoVariacaoResponse enviar(@PathVariable Long variacaoId,
                                       @RequestParam("arquivo") MultipartFile arquivo,
                                       @RequestParam("textoAlternativo") String textoAlternativo) throws IOException {
        usuarioAtual.exigirAdministradorDaUnidade(fotos.unidadeDaVariacao(variacaoId));
        return fotos.enviar(variacaoId, arquivo.getBytes(), textoAlternativo);
    }

    @GetMapping("/variacoes/{variacaoId}/fotos")
    public List<FotoVariacaoResponse> listar(
            @PathVariable Long variacaoId,
            @RequestParam(name = "somenteVisiveis", defaultValue = "true") boolean somenteVisiveis) {
        if (somenteVisiveis) {
            return fotos.listarPublicas(variacaoId);
        }
        usuarioAtual.exigirAdministradorDaUnidade(fotos.unidadeDaVariacao(variacaoId));
        return fotos.listarTodas(variacaoId);
    }

    @PutMapping("/fotos/{fotoId}")
    public FotoVariacaoResponse descrever(@PathVariable Long fotoId, @Valid @RequestBody FotoVariacaoRequest request) {
        usuarioAtual.exigirAdministradorDaUnidade(fotos.unidadeDaFoto(fotoId));
        return fotos.descrever(fotoId, request.textoAlternativo(), request.ordem());
    }

    @PatchMapping("/fotos/{fotoId}/capa")
    public FotoVariacaoResponse definirCapa(@PathVariable Long fotoId) {
        usuarioAtual.exigirAdministradorDaUnidade(fotos.unidadeDaFoto(fotoId));
        return fotos.definirCapa(fotoId);
    }

    @DeleteMapping("/fotos/{fotoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void apagar(@PathVariable Long fotoId) {
        usuarioAtual.exigirAdministradorDaUnidade(fotos.unidadeDaFoto(fotoId));
        fotos.apagar(fotoId);
    }

    /**
     * Bytes da imagem. URL sem extensao, {@code nosniff} e {@code inline}; foto
     * publica pode ficar um dia em cache, foto que so o administrador ve nao.
     */
    @GetMapping("/fotos/{fotoId}/conteudo")
    public ResponseEntity<byte[]> conteudo(@PathVariable Long fotoId,
                                           @RequestHeader(name = HttpHeaders.IF_NONE_MATCH, required = false)
                                           String versaoDoNavegador) {
        return servir(fotos.conteudo(fotoId, administraAFilialDa(fotoId)), versaoDoNavegador);
    }

    /** Miniatura de ate 400 px, com as mesmas regras e cabecalhos do conteudo. */
    @GetMapping("/fotos/{fotoId}/miniatura")
    public ResponseEntity<byte[]> miniatura(@PathVariable Long fotoId,
                                            @RequestHeader(name = HttpHeaders.IF_NONE_MATCH, required = false)
                                            String versaoDoNavegador) {
        return servir(fotos.miniatura(fotoId, administraAFilialDa(fotoId)), versaoDoNavegador);
    }

    private boolean administraAFilialDa(Long fotoId) {
        return usuarioAtual.administraUnidade(fotos.unidadeDaFoto(fotoId));
    }

    private static ResponseEntity<byte[]> servir(ConteudoDeFoto conteudo, String versaoDoNavegador) {
        CacheControl cache = conteudo.publica()
                ? CacheControl.maxAge(CACHE_PUBLICO).cachePublic()
                : CacheControl.noStore();
        if (conteudo.etag().equals(versaoDoNavegador)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(conteudo.etag()).cacheControl(cache).build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(conteudo.tipoConteudo()))
                .contentLength(conteudo.bytes().length)
                .eTag(conteudo.etag())
                .cacheControl(cache)
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .body(conteudo.bytes());
    }
}
