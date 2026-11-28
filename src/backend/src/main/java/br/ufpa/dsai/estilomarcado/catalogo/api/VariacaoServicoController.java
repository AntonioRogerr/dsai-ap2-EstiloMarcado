package br.ufpa.dsai.estilomarcado.catalogo.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import br.ufpa.dsai.estilomarcado.autenticacao.security.UsuarioAtual;
import br.ufpa.dsai.estilomarcado.catalogo.api.dto.VariacaoServicoRequest;
import br.ufpa.dsai.estilomarcado.catalogo.api.dto.VariacaoServicoResponse;
import br.ufpa.dsai.estilomarcado.catalogo.service.VariacaoServicoService;
import jakarta.validation.Valid;

/**
 * Variacoes de servico. A lista publica mostra so as ativas de um servico
 * agendavel; o restante exige o administrador da filial do servico.
 */
@RestController
@RequestMapping("/api")
public class VariacaoServicoController {

    private final VariacaoServicoService variacoes;
    private final UsuarioAtual usuarioAtual;

    public VariacaoServicoController(VariacaoServicoService variacoes, UsuarioAtual usuarioAtual) {
        this.variacoes = variacoes;
        this.usuarioAtual = usuarioAtual;
    }

    @GetMapping("/servicos/{servicoId}/variacoes")
    public List<VariacaoServicoResponse> listar(
            @PathVariable Long servicoId,
            @RequestParam(name = "somenteAtivas", defaultValue = "true") boolean somenteAtivas) {
        if (somenteAtivas) {
            return variacoes.listarPublicas(servicoId);
        }
        usuarioAtual.exigirAdministradorDaUnidade(variacoes.unidadeDoServico(servicoId));
        return variacoes.listarTodas(servicoId);
    }

    @PostMapping("/servicos/{servicoId}/variacoes")
    @ResponseStatus(HttpStatus.CREATED)
    public VariacaoServicoResponse criar(@PathVariable Long servicoId,
                                         @Valid @RequestBody VariacaoServicoRequest request) {
        usuarioAtual.exigirAdministradorDaUnidade(variacoes.unidadeDoServico(servicoId));
        return variacoes.criar(servicoId, request);
    }

    @PutMapping("/variacoes/{id}")
    public VariacaoServicoResponse atualizar(@PathVariable Long id,
                                             @Valid @RequestBody VariacaoServicoRequest request) {
        usuarioAtual.exigirAdministradorDaUnidade(variacoes.unidadeDa(id));
        return variacoes.atualizar(id, request);
    }

    @PatchMapping("/variacoes/{id}/{acao:ativar|desativar}")
    public VariacaoServicoResponse alterarAtiva(@PathVariable Long id, @PathVariable String acao) {
        usuarioAtual.exigirAdministradorDaUnidade(variacoes.unidadeDa(id));
        return variacoes.alterarAtiva(id, "ativar".equals(acao));
    }
}
