package br.ufpa.dsai.estilomarcado.versao;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class VersaoController {
    private final VersaoService service;

    public VersaoController(VersaoService service) { this.service = service; }

    /** Sem cache: o smoke test do deploy precisa ver a versao recem-publicada. */
    @GetMapping("/api/versao")
    public ResponseEntity<VersaoService.Versao> versao() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.atual());
    }
}
