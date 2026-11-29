package br.ufpa.dsai.estilomarcado.catalogo.api.exception;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import br.ufpa.dsai.estilomarcado.autenticacao.exception.CredenciaisInvalidasException;
import br.ufpa.dsai.estilomarcado.autenticacao.exception.LimiteTentativasException;
import br.ufpa.dsai.estilomarcado.autenticacao.exception.TokenInvalidoException;
import br.ufpa.dsai.estilomarcado.disponibilidade.exception.ConflitoAtendimentoException;
import br.ufpa.dsai.estilomarcado.disponibilidade.exception.ItemConflito;
import br.ufpa.dsai.estilomarcado.agendamento.AgendamentoConflitoException;
import br.ufpa.dsai.estilomarcado.estabelecimento.service.ConsultaFiliaisInvalidaException;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Traduz excecoes do catalogo de servicos em respostas HTTP consistentes.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MailException.class)
    public ResponseEntity<ErroResponse> handleEmail(MailException ex) {
        log.error("Falha no envio de e-mail", ex);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ErroResponse(503, "Envio de e-mail indisponivel. Tente novamente mais tarde."));
    }

    @ExceptionHandler(ConsultaFiliaisInvalidaException.class)
    public ResponseEntity<ErroResponse> handleConsultaFiliais(ConsultaFiliaisInvalidaException ex) {
        return ResponseEntity.badRequest().body(new ErroResponse(400,
                "filtros invalidos", Map.of(ex.getCampo(), ex.getMessage())));
    }

    @ExceptionHandler(AgendamentoConflitoException.class)
    public ResponseEntity<ErroAgendamentoResponse> handleAgendamento(AgendamentoConflitoException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ErroAgendamentoResponse(409, ex.getCodigo(), ex.getMessage(), Instant.now()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErroAgendamentoResponse> handleIntegridade(DataIntegrityViolationException ex) {
        Throwable causa = ex.getMostSpecificCause();
        if (causa instanceof java.sql.SQLException sql && "23P01".equals(sql.getSQLState())) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ErroAgendamentoResponse(409, "HORARIO_INDISPONIVEL", "horario indisponivel", Instant.now()));
        }
        if (causa instanceof java.sql.SQLException sql && "23505".equals(sql.getSQLState())
                && causa.getMessage() != null) {
            for (Map.Entry<String, String[]> nome : NOMES_UNICOS_DO_CATALOGO.entrySet()) {
                if (causa.getMessage().contains(nome.getKey())) {
                    return ResponseEntity.status(HttpStatus.CONFLICT).body(new ErroAgendamentoResponse(
                            409, nome.getValue()[0], nome.getValue()[1], Instant.now()));
                }
            }
        }
        throw ex;
    }

    /**
     * Indices unicos de nome do catalogo: a validacao da aplicacao cobre o caso
     * comum, e estes cobrem dois cadastros simultaneos com o mesmo nome.
     */
    private static final Map<String, String[]> NOMES_UNICOS_DO_CATALOGO = Map.of(
            "uk_servico_unidade_nome_normalizado",
            new String[] {"SERVICO_DUPLICADO", "nome de servico ja utilizado nesta filial"},
            "uk_categoria_servico_unidade_nome_normalizado",
            new String[] {"CATEGORIA_DUPLICADA", "nome de categoria ja utilizado nesta filial"},
            "uk_variacao_servico_servico_nome_normalizado",
            new String[] {"VARIACAO_DUPLICADA", "nome de variacao ja utilizado neste servico"});

    public record ErroAgendamentoResponse(int status, String codigo, String mensagem, Instant timestamp) {}

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErroResponse> handleAutenticacao(AuthenticationException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new ErroResponse(HttpStatus.UNAUTHORIZED.value(), "autenticacao necessaria"));
    }

    @ExceptionHandler(CredenciaisInvalidasException.class)
    public ResponseEntity<ErroResponse> handleCredenciais(CredenciaisInvalidasException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new ErroResponse(HttpStatus.UNAUTHORIZED.value(), ex.getMessage()));
    }

    @ExceptionHandler(TokenInvalidoException.class)
    public ResponseEntity<ErroResponse> handleToken(TokenInvalidoException ex) {
        return ResponseEntity.unprocessableEntity()
                .body(new ErroResponse(HttpStatus.UNPROCESSABLE_ENTITY.value(), ex.getMessage()));
    }

    @ExceptionHandler(LimiteTentativasException.class)
    public ResponseEntity<ErroResponse> handleLimite(LimiteTentativasException ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .body(new ErroResponse(HttpStatus.TOO_MANY_REQUESTS.value(), ex.getMessage()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErroResponse> handleAcessoNegado(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new ErroResponse(HttpStatus.FORBIDDEN.value(), "acesso negado"));
    }

    /** Upload acima do limite do multipart: barrado antes de chegar ao controller. */
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<ErroResponse> handleArquivoGrande(
            org.springframework.web.multipart.MaxUploadSizeExceededException ex) {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body(new ErroResponse(HttpStatus.PAYLOAD_TOO_LARGE.value(), "a imagem deve ter no maximo 2 MB"));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErroResponse> handleJsonInvalido(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest()
                .body(new ErroResponse(HttpStatus.BAD_REQUEST.value(), "requisicao invalida"));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErroResponse> handleArgumento(IllegalArgumentException ex) {
        return ResponseEntity.badRequest()
                .body(new ErroResponse(HttpStatus.BAD_REQUEST.value(), ex.getMessage()));
    }

    @ExceptionHandler(RecursoNaoEncontradoException.class)
    public ResponseEntity<ErroResponse> handleNaoEncontrado(RecursoNaoEncontradoException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErroResponse(HttpStatus.NOT_FOUND.value(), ex.getMessage()));
    }

    @ExceptionHandler(ConflitoException.class)
    public ResponseEntity<ErroResponse> handleConflito(ConflitoException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ErroResponse(HttpStatus.CONFLICT.value(), ex.getMessage()));
    }

    @ExceptionHandler(ConflitoAtendimentoException.class)
    public ResponseEntity<ErroConflitoResponse> handleConflitoAtendimento(ConflitoAtendimentoException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ErroConflitoResponse(HttpStatus.CONFLICT.value(), ex.getMessage(),
                        ex.getConflitos(), Instant.now()));
    }

    @ExceptionHandler(RegraDeNegocioException.class)
    public ResponseEntity<ErroResponse> handleRegraDeNegocio(RegraDeNegocioException ex) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(new ErroResponse(HttpStatus.UNPROCESSABLE_ENTITY.value(), ex.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErroResponse> handleValidacao(MethodArgumentNotValidException ex) {
        Map<String, String> campos = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(erro -> campos.putIfAbsent(erro.getField(), erro.getDefaultMessage()));

        ErroResponse resposta = new ErroResponse(HttpStatus.BAD_REQUEST.value(),
                "requisicao invalida", campos);
        return ResponseEntity.badRequest().body(resposta);
    }

    public record ErroConflitoResponse(int status, String mensagem, List<ItemConflito> conflitos,
                                       Instant timestamp) {
    }

    public record ErroResponse(int status, String mensagem, Map<String, String> campos, Instant timestamp) {
        public ErroResponse(int status, String mensagem) {
            this(status, mensagem, Map.of(), Instant.now());
        }

        public ErroResponse(int status, String mensagem, Map<String, String> campos) {
            this(status, mensagem, campos, Instant.now());
        }
    }
}
