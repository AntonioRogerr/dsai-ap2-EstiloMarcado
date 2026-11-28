package br.ufpa.dsai.estilomarcado.catalogo.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.ufpa.dsai.estilomarcado.autenticacao.security.UsuarioAtual;
import br.ufpa.dsai.estilomarcado.catalogo.api.dto.CategoriaServicoRequest;
import br.ufpa.dsai.estilomarcado.catalogo.api.dto.CategoriaServicoResponse;
import br.ufpa.dsai.estilomarcado.catalogo.service.CategoriaServicoService;
import jakarta.validation.Valid;

/**
 * Categorias de servico, administradas so pela propria filial. O publico ve
 * as categorias ativas pelo catalogo da filial, nao por esta API.
 */
@RestController
@RequestMapping("/api")
public class CategoriaServicoController {

    private final CategoriaServicoService categorias;
    private final UsuarioAtual usuarioAtual;

    public CategoriaServicoController(CategoriaServicoService categorias, UsuarioAtual usuarioAtual) {
        this.categorias = categorias;
        this.usuarioAtual = usuarioAtual;
    }

    @GetMapping("/unidades/{unidadeId}/categorias")
    public List<CategoriaServicoResponse> listar(@PathVariable Long unidadeId) {
        usuarioAtual.exigirAdministradorDaUnidade(unidadeId);
        return categorias.listar(unidadeId);
    }

    @PostMapping("/unidades/{unidadeId}/categorias")
    @ResponseStatus(HttpStatus.CREATED)
    public CategoriaServicoResponse criar(@PathVariable Long unidadeId,
                                          @Valid @RequestBody CategoriaServicoRequest request) {
        usuarioAtual.exigirAdministradorDaUnidade(unidadeId);
        return categorias.criar(unidadeId, request);
    }

    @PutMapping("/categorias/{id}")
    public CategoriaServicoResponse atualizar(@PathVariable Long id,
                                              @Valid @RequestBody CategoriaServicoRequest request) {
        usuarioAtual.exigirAdministradorDaUnidade(categorias.unidadeDa(id));
        return categorias.atualizar(id, request);
    }

    @PatchMapping("/categorias/{id}/ativar")
    public CategoriaServicoResponse ativar(@PathVariable Long id) {
        usuarioAtual.exigirAdministradorDaUnidade(categorias.unidadeDa(id));
        return categorias.alterarAtiva(id, true);
    }

    @PatchMapping("/categorias/{id}/desativar")
    public CategoriaServicoResponse desativar(@PathVariable Long id) {
        usuarioAtual.exigirAdministradorDaUnidade(categorias.unidadeDa(id));
        return categorias.alterarAtiva(id, false);
    }
}
