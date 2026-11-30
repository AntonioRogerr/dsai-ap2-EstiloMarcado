package br.ufpa.dsai.estilomarcado.catalogo.condicao;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import br.ufpa.dsai.estilomarcado.autenticacao.security.UsuarioAtual;
import jakarta.validation.Valid;

/** Condicoes por profissional, administradas so pela filial do servico. */
@RestController
@RequestMapping("/api/servicos/{servicoId}")
public class CondicaoProfissionalController {

    private final CondicaoProfissionalService service;
    private final UsuarioAtual usuarioAtual;

    public CondicaoProfissionalController(CondicaoProfissionalService service, UsuarioAtual usuarioAtual) {
        this.service = service;
        this.usuarioAtual = usuarioAtual;
    }

    @GetMapping("/condicoes")
    public List<CondicaoProfissionalResponse> listar(@PathVariable Long servicoId) {
        usuarioAtual.exigirAdministradorDaUnidade(service.unidadeDoServico(servicoId));
        return service.listar(servicoId);
    }

    @PutMapping("/profissionais/{profissionalId}/condicoes")
    public CondicaoProfissionalResponse definir(@PathVariable Long servicoId, @PathVariable Long profissionalId,
                                                @Valid @RequestBody CondicaoProfissionalRequest request) {
        usuarioAtual.exigirAdministradorDaUnidade(service.unidadeDoServico(servicoId));
        return service.definir(servicoId, profissionalId, request);
    }

    @DeleteMapping("/profissionais/{profissionalId}/condicoes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remover(@PathVariable Long servicoId, @PathVariable Long profissionalId) {
        usuarioAtual.exigirAdministradorDaUnidade(service.unidadeDoServico(servicoId));
        service.remover(servicoId, profissionalId);
    }
}
