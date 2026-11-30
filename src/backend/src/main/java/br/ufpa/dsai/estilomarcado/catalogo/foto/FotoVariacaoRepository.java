package br.ufpa.dsai.estilomarcado.catalogo.foto;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FotoVariacaoRepository extends JpaRepository<FotoVariacao, Long> {

    List<FotoVariacao> findByVariacaoIdOrderByOrdemAscIdAsc(Long variacaoId);

    long countByVariacaoId(Long variacaoId);

    /**
     * So o id da variacao da foto, sem carregar a foto no contexto de
     * persistencia: assim a leitura da foto depois da trava vai ao banco.
     */
    @Query("select f.variacao.id from FotoVariacao f where f.id = :id")
    Optional<Long> variacaoDaFoto(@Param("id") Long fotoId);

    @Query("select coalesce(max(f.ordem), -1) from FotoVariacao f where f.variacao.id = :variacao")
    int maiorOrdem(@Param("variacao") Long variacaoId);

    /** Capas das variacoes pedidas, para o catalogo publico montar a vitrine numa consulta. */
    List<FotoVariacao> findByVariacaoIdInAndCapaTrue(Collection<Long> variacaoIds);

    /** Tira a marca de capa da variacao antes de marcar outra foto (o indice permite uma so). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update FotoVariacao f set f.capa = false where f.variacao.id = :variacao and f.capa = true")
    int desmarcarCapa(@Param("variacao") Long variacaoId);
}
