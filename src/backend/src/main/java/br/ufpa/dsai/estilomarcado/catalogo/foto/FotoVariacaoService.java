package br.ufpa.dsai.estilomarcado.catalogo.foto;

import java.time.Clock;
import java.util.List;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RecursoNaoEncontradoException;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RegraDeNegocioException;
import br.ufpa.dsai.estilomarcado.catalogo.model.VariacaoServico;
import br.ufpa.dsai.estilomarcado.catalogo.repository.VariacaoServicoRepository;

/**
 * Fotos das variacoes. A permissao do administrador da filial e conferida no
 * controller; aqui ficam as regras do dado. Toda mudanca trava antes a linha
 * da variacao, para o limite de fotos e a capa valerem tambem com envios
 * simultaneos.
 */
@Service
public class FotoVariacaoService {

    public static final int LIMITE_POR_VARIACAO = 8;
    static final int TEXTO_MINIMO = 3;
    static final int TEXTO_MAXIMO = 200;
    static final int ORDEM_MAXIMA = 999;

    private final FotoVariacaoRepository fotos;
    private final VariacaoServicoRepository variacoes;
    private final ArmazenamentoDeFotos armazenamento;
    private final Clock clock;

    public FotoVariacaoService(FotoVariacaoRepository fotos, VariacaoServicoRepository variacoes,
                               ArmazenamentoDeFotos armazenamento, Clock clock) {
        this.fotos = fotos;
        this.variacoes = variacoes;
        this.armazenamento = armazenamento;
        this.clock = clock;
    }

    /**
     * Valida, regrava e guarda a imagem. A primeira foto da variacao vira a
     * capa; as seguintes entram depois da ultima na ordem.
     */
    @Transactional
    public FotoVariacaoResponse enviar(Long variacaoId, byte[] arquivo, String textoAlternativo) {
        String texto = textoAlternativo(textoAlternativo);
        VariacaoServico variacao = travarVariacao(variacaoId);
        long existentes = fotos.countByVariacaoId(variacaoId);
        if (existentes >= LIMITE_POR_VARIACAO) {
            throw new RegraDeNegocioException("cada variacao aceita no maximo " + LIMITE_POR_VARIACAO + " fotos");
        }
        ImagemValidada imagem = ValidadorDeImagem.validar(arquivo);

        String nome = ArmazenamentoDeFotos.novoNome();
        armazenamento.gravar(nome, imagem.bytes());
        // Se a transacao for desfeita, o arquivo ja gravado nao fica orfao.
        depoisDaTransacao(() -> { }, () -> armazenamento.apagar(nome));

        FotoVariacao foto = new FotoVariacao(variacao, nome, imagem, texto, fotos.maiorOrdem(variacaoId) + 1,
                clock.instant());
        GeradorDeMiniatura.gerar(imagem).ifPresent(miniatura -> {
            String nomeDaMiniatura = ArmazenamentoDeFotos.novoNome();
            armazenamento.gravar(nomeDaMiniatura, miniatura.bytes());
            depoisDaTransacao(() -> { }, () -> armazenamento.apagar(nomeDaMiniatura));
            foto.comMiniatura(nomeDaMiniatura, miniatura);
        });
        foto.marcarCapa(existentes == 0);
        return FotoVariacaoResponse.from(fotos.save(foto));
    }

    /** Muda o texto alternativo e a posicao da foto. */
    @Transactional
    public FotoVariacaoResponse descrever(Long fotoId, String textoAlternativo, Integer ordem) {
        String texto = textoAlternativo(textoAlternativo);
        if (ordem == null || ordem < 0 || ordem > ORDEM_MAXIMA) {
            throw new IllegalArgumentException("ordem deve estar entre 0 e " + ORDEM_MAXIMA);
        }
        FotoVariacao foto = travarFoto(fotoId);
        foto.descrever(texto, ordem);
        return FotoVariacaoResponse.from(fotos.save(foto));
    }

    /** Marca a foto como capa e tira a marca da capa anterior da mesma variacao. */
    @Transactional
    public FotoVariacaoResponse definirCapa(Long fotoId) {
        FotoVariacao foto = travarFoto(fotoId);
        if (foto.isCapa()) {
            return FotoVariacaoResponse.from(foto);
        }
        // O update limpa o contexto de persistencia; a foto e lida de novo depois dele.
        fotos.desmarcarCapa(foto.getVariacao().getId());
        FotoVariacao nova = buscarFoto(fotoId);
        nova.marcarCapa(true);
        return FotoVariacaoResponse.from(fotos.saveAndFlush(nova));
    }

    /**
     * Apaga a foto. Se era a capa, a proxima pela ordem assume. O arquivo so
     * sai do disco depois do commit, para um rollback nao deixar a foto sem
     * bytes.
     */
    @Transactional
    public void apagar(Long fotoId) {
        FotoVariacao foto = travarFoto(fotoId);
        Long variacaoId = foto.getVariacao().getId();
        String arquivo = foto.getArquivo();
        String miniatura = foto.temMiniaturaPropria() ? foto.getArquivoDaMiniatura() : null;
        boolean eraCapa = foto.isCapa();
        fotos.delete(foto);
        fotos.flush();
        if (eraCapa) {
            fotos.findByVariacaoIdOrderByOrdemAscIdAsc(variacaoId).stream().findFirst()
                    .ifPresent(proxima -> proxima.marcarCapa(true));
        }
        depoisDaTransacao(() -> {
            armazenamento.apagar(arquivo);
            if (miniatura != null) {
                armazenamento.apagar(miniatura);
            }
        }, () -> { });
    }

    /**
     * Bytes da foto. O publico so recebe foto de variacao visivel; quem
     * administra a filial recebe qualquer uma dela. Sem acesso, ou com o
     * arquivo ausente, responde 404.
     */
    @Transactional(readOnly = true)
    public ConteudoDeFoto conteudo(Long fotoId, boolean administraAFilial) {
        return servir(fotoId, administraAFilial, false);
    }

    /** Como {@link #conteudo}, mas com a miniatura (ou a original, se ela ja e pequena). */
    @Transactional(readOnly = true)
    public ConteudoDeFoto miniatura(Long fotoId, boolean administraAFilial) {
        return servir(fotoId, administraAFilial, true);
    }

    private ConteudoDeFoto servir(Long fotoId, boolean administraAFilial, boolean miniatura) {
        FotoVariacao foto = buscarFoto(fotoId);
        boolean publica = visivelAoPublico(foto.getVariacao());
        if (!publica && !administraAFilial) {
            throw new RecursoNaoEncontradoException("foto " + fotoId + " nao encontrada");
        }
        String arquivo = miniatura ? foto.getArquivoDaMiniatura() : foto.getArquivo();
        byte[] bytes = armazenamento.ler(arquivo)
                .orElseThrow(() -> new RecursoNaoEncontradoException("foto " + fotoId + " nao encontrada"));
        return new ConteudoDeFoto(bytes, foto.getTipoConteudo(), "\"" + arquivo + "\"", publica);
    }

    /**
     * Conteudo servido em {@code GET /api/fotos/{id}/conteudo}. O ETag e o nome
     * do arquivo: os bytes de um nome nunca mudam, entao ele identifica a versao.
     */
    public record ConteudoDeFoto(byte[] bytes, String tipoConteudo, String etag, boolean publica) {
    }

    /** Filial dona da foto, para o controller conferir a permissao. */
    @Transactional(readOnly = true)
    public Long unidadeDaFoto(Long fotoId) {
        return buscarFoto(fotoId).getVariacao().getServico().getUnidade().getId();
    }

    /** Fotos de qualquer variacao, ativa ou nao, para o administrador. */
    @Transactional(readOnly = true)
    public List<FotoVariacaoResponse> listarTodas(Long variacaoId) {
        buscarVariacao(variacaoId);
        return listar(variacaoId);
    }

    /** Fotos que o publico ve: so de variacao ativa de servico agendavel. */
    @Transactional(readOnly = true)
    public List<FotoVariacaoResponse> listarPublicas(Long variacaoId) {
        if (!visivelAoPublico(buscarVariacao(variacaoId))) {
            throw new RecursoNaoEncontradoException("variacao nao encontrada");
        }
        return listar(variacaoId);
    }

    /** Filial da variacao, para o controller conferir a permissao. */
    @Transactional(readOnly = true)
    public Long unidadeDaVariacao(Long variacaoId) {
        return buscarVariacao(variacaoId).getServico().getUnidade().getId();
    }

    static boolean visivelAoPublico(VariacaoServico variacao) {
        return variacao.isAtiva() && variacao.getServico().isAgendavel();
    }

    VariacaoServico travarVariacao(Long variacaoId) {
        VariacaoServico variacao = variacoes.travar(variacaoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("variacao " + variacaoId + " nao encontrada"));
        if (!variacao.getServico().getUnidade().isAtiva()) {
            throw new AccessDeniedException("filial inativa");
        }
        return variacao;
    }

    /**
     * Trava a variacao da foto e so entao le a foto. A primeira consulta busca
     * apenas o id da variacao: se carregasse a foto, o findById depois da trava
     * devolveria a mesma instancia em memoria, com o estado de antes da trava.
     * Foto apagada por outra transacao enquanto esperava a trava responde 404.
     */
    private FotoVariacao travarFoto(Long fotoId) {
        Long variacaoId = fotos.variacaoDaFoto(fotoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("foto " + fotoId + " nao encontrada"));
        travarVariacao(variacaoId);
        return buscarFoto(fotoId);
    }

    private FotoVariacao buscarFoto(Long fotoId) {
        return fotos.findById(fotoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("foto " + fotoId + " nao encontrada"));
    }

    static String textoAlternativo(String texto) {
        String aparado = texto == null ? "" : texto.trim();
        if (aparado.length() < TEXTO_MINIMO || aparado.length() > TEXTO_MAXIMO) {
            throw new IllegalArgumentException("textoAlternativo deve ter entre " + TEXTO_MINIMO + " e "
                    + TEXTO_MAXIMO + " caracteres");
        }
        return aparado;
    }

    /**
     * Roda {@code aoConfirmar} depois do commit e {@code aoDesfazer} depois de
     * um rollback. Fora de transacao (testes de unidade), confirma na hora.
     */
    static void depoisDaTransacao(Runnable aoConfirmar, Runnable aoDesfazer) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            aoConfirmar.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                (status == STATUS_COMMITTED ? aoConfirmar : aoDesfazer).run();
            }
        });
    }

    private List<FotoVariacaoResponse> listar(Long variacaoId) {
        return fotos.findByVariacaoIdOrderByOrdemAscIdAsc(variacaoId).stream()
                .map(FotoVariacaoResponse::from)
                .toList();
    }

    private VariacaoServico buscarVariacao(Long variacaoId) {
        return variacoes.findById(variacaoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("variacao " + variacaoId + " nao encontrada"));
    }
}
