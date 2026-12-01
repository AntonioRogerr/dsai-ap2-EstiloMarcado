package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.time.Clock;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.autenticacao.repository.UsuarioRepository;
import br.ufpa.dsai.estilomarcado.autenticacao.security.UsuarioPrincipal;
import br.ufpa.dsai.estilomarcado.fidelidade.AcessoAoPrograma;

/**
 * Validade dos pontos de um estabelecimento. A mudanca vale para os creditos
 * feitos depois dela; os lotes ja abertos mantem o vencimento.
 */
@Service
public class ValidadeDosPontosService {

    /** Corpo e resposta. {@code dias} nulo: os pontos nao vencem. */
    public record Validade(Integer dias, Instant atualizadaEm, String atualizadaPor) {}

    public record Pedido(Integer dias) {}

    private final AcessoAoPrograma acesso;
    private final ValidadeDosPontosRepository validades;
    private final UsuarioRepository usuarios;
    private final Clock clock;

    public ValidadeDosPontosService(AcessoAoPrograma acesso, ValidadeDosPontosRepository validades,
                                    UsuarioRepository usuarios, Clock clock) {
        this.acesso = acesso;
        this.validades = validades;
        this.usuarios = usuarios;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Validade consultar(Long estabelecimentoId) {
        acesso.exigirEquipe(estabelecimentoId);
        return validades.findById(estabelecimentoId).map(ValidadeDosPontosService::resposta)
                .orElse(new Validade(null, null, null));
    }

    @Transactional
    public Validade alterar(Long estabelecimentoId, Pedido pedido) {
        UsuarioPrincipal sessao = acesso.exigirGestor(estabelecimentoId);
        Integer dias = pedido == null ? null : pedido.dias();
        if (dias != null && (dias < ValidadeDosPontos.DIAS_MINIMOS || dias > ValidadeDosPontos.DIAS_MAXIMOS)) {
            throw new IllegalArgumentException("validade deve ficar entre " + ValidadeDosPontos.DIAS_MINIMOS
                    + " e " + ValidadeDosPontos.DIAS_MAXIMOS + " dias, ou vazia para os pontos nao vencerem");
        }
        ValidadeDosPontos validade = validades.findById(estabelecimentoId)
                .orElseGet(() -> new ValidadeDosPontos(estabelecimentoId));
        validade.alterar(dias, usuarios.getReferenceById(sessao.id()), clock.instant());
        return resposta(validades.save(validade));
    }

    private static Validade resposta(ValidadeDosPontos validade) {
        return new Validade(validade.getDias(), validade.getAtualizadaEm(), validade.getAtualizadaPor().getNome());
    }
}
