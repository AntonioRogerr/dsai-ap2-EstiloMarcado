package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface CarteiraDePontosRepository extends JpaRepository<CarteiraDePontos, Long> {

    Optional<CarteiraDePontos> findByClienteIdAndEstabelecimentoId(Long clienteId, Long estabelecimentoId);

    /**
     * Cria a carteira se ainda nao existe. Duas transacoes que criam ao mesmo
     * tempo nao falham: a segunda encontra a linha da primeira.
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            insert into carteira_pontos(cliente_id, estabelecimento_id, saldo, criada_em, atualizada_em)
            values (:clienteId, :estabelecimentoId, 0, :agora, :agora)
            on conflict (cliente_id, estabelecimento_id) do nothing
            """)
    void garantir(@Param("clienteId") Long clienteId, @Param("estabelecimentoId") Long estabelecimentoId,
                  @Param("agora") Instant agora);

    /** A carteira com a linha travada ate o fim da transacao. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select c from CarteiraDePontos c
             where c.cliente.id = :clienteId and c.estabelecimento.id = :estabelecimentoId
            """)
    Optional<CarteiraDePontos> travar(@Param("clienteId") Long clienteId,
                                      @Param("estabelecimentoId") Long estabelecimentoId);

    /** A carteira pelo id, com a linha travada ate o fim da transacao. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CarteiraDePontos c where c.id = :id")
    Optional<CarteiraDePontos> travarPorId(@Param("id") Long id);

    /** Verdadeiro quando o cliente tem algum atendimento numa filial do estabelecimento. */
    @Query("""
            select count(a) > 0 from Atendimento a
             where a.cliente.id = :clienteId and a.profissional.unidade.estabelecimento.id = :estabelecimentoId
            """)
    boolean clienteAtendidoNoEstabelecimento(@Param("clienteId") Long clienteId,
                                             @Param("estabelecimentoId") Long estabelecimentoId);

    /** Carteiras do cliente, pelo nome do estabelecimento. */
    @Query("""
            select c from CarteiraDePontos c join fetch c.estabelecimento e
             where c.cliente.id = :clienteId order by e.nome, c.id
            """)
    java.util.List<CarteiraDePontos> doCliente(@Param("clienteId") Long clienteId);

    /** Carteiras do estabelecimento, pelo nome do cliente; {@code busca} vazia traz todas. */
    @Query(value = """
            select c from CarteiraDePontos c join fetch c.cliente cl
             where c.estabelecimento.id = :estabelecimentoId
               and lower(cl.nome) like concat('%', lower(:busca), '%')
             order by cl.nome, c.id
            """, countQuery = """
            select count(c) from CarteiraDePontos c join c.cliente cl
             where c.estabelecimento.id = :estabelecimentoId
               and lower(cl.nome) like concat('%', lower(:busca), '%')
            """)
    Page<CarteiraDePontos> doEstabelecimento(@Param("estabelecimentoId") Long estabelecimentoId,
                                             @Param("busca") String busca, Pageable pagina);
}
