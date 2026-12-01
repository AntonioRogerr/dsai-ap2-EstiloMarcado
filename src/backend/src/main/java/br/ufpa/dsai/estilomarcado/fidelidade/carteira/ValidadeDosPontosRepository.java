package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ValidadeDosPontosRepository extends JpaRepository<ValidadeDosPontos, Long> {

    /** Dias de validade do estabelecimento, ou nulo quando os pontos nao vencem. */
    default Integer diasDe(Long estabelecimentoId) {
        return findById(estabelecimentoId).map(ValidadeDosPontos::getDias).orElse(null);
    }
}
