package br.ufpa.dsai.estilomarcado.catalogo;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import org.springframework.test.web.servlet.request.RequestPostProcessor;

import br.ufpa.dsai.estilomarcado.autenticacao.model.PerfilUsuario;
import br.ufpa.dsai.estilomarcado.autenticacao.security.UsuarioPrincipal;

/**
 * Autentica requisicoes do MockMvc com o mesmo principal que a sessao real
 * grava, sem passar pelo login. Serve aos testes de API do catalogo, que
 * conferem permissao por perfil e filial.
 */
final class AcessoDeTeste {

    private AcessoDeTeste() {
    }

    static RequestPostProcessor administradorDa(Long unidadeId) {
        return user(new UsuarioPrincipal(900L, "Admin", "admin@example.com",
                PerfilUsuario.ADMINISTRADOR, unidadeId, null));
    }

    static RequestPostProcessor cliente() {
        return user(new UsuarioPrincipal(901L, "Cliente", "cliente@example.com",
                PerfilUsuario.CLIENTE, null, null));
    }
}
