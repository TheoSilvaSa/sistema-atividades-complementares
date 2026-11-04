package br.edu.tcc.atividades.exception;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import br.edu.tcc.atividades.security.MotivoRecusaSessao;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(RecursoNaoEncontradoException.class)
    public ProblemDetail handleRecursoNaoEncontrado(RecursoNaoEncontradoException ex) {
        return ProblemDetailFactory.criar(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(DuplicidadeDocumentoException.class)
    public ProblemDetail handleDuplicidadeDocumento(DuplicidadeDocumentoException ex) {
        return ProblemDetailFactory.criar(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(DecisaoConcorrenteException.class)
    public ProblemDetail handleDecisaoConcorrente(DecisaoConcorrenteException ex) {
        ProblemDetail problemDetail = ProblemDetailFactory.criar(HttpStatus.CONFLICT, ex.getMessage());
        problemDetail.setProperty("codigo", DecisaoConcorrenteException.CODIGO);
        return problemDetail;
    }

    @ExceptionHandler(DecisaoEmAndamentoException.class)
    public ProblemDetail handleDecisaoEmAndamento(DecisaoEmAndamentoException ex) {
        ProblemDetail problemDetail = ProblemDetailFactory.criar(HttpStatus.CONFLICT, ex.getMessage());
        problemDetail.setProperty("codigo", DecisaoEmAndamentoException.CODIGO);
        return problemDetail;
    }

    @ExceptionHandler(ProtocoloFinalizadoException.class)
    public ProblemDetail handleProtocoloFinalizado(ProtocoloFinalizadoException ex) {
        ProblemDetail problemDetail = ProblemDetailFactory.criar(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problemDetail.setProperty("codigo", ProtocoloFinalizadoException.CODIGO);
        return problemDetail;
    }

    @ExceptionHandler(RegraNegocioException.class)
    public ProblemDetail handleRegraNegocio(RegraNegocioException ex) {
        return ProblemDetailFactory.criar(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
    }

    @ExceptionHandler(CampoRegraNegocioException.class)
    public ProblemDetail handleCampoRegraNegocio(CampoRegraNegocioException ex) {
        ProblemDetail problemDetail = ProblemDetailFactory.criar(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problemDetail.setProperty("errors", Map.of(ex.getCampo(), ex.getMessage()));
        return problemDetail;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
        ProblemDetail problemDetail = ProblemDetailFactory.criar(HttpStatus.BAD_REQUEST, "Um ou mais campos são inválidos.");
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
            .forEach(fieldError -> errors.put(fieldError.getField(), fieldError.getDefaultMessage()));
        problemDetail.setProperty("errors", errors);
        return problemDetail;
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException ex) {
        ProblemDetail problemDetail = ProblemDetailFactory.criar(HttpStatus.BAD_REQUEST, "Um ou mais parâmetros são inválidos.");
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getConstraintViolations()
            .forEach(violation -> errors.put(violation.getPropertyPath().toString(), violation.getMessage()));
        problemDetail.setProperty("errors", errors);
        return problemDetail;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleHttpMessageNotReadable(HttpMessageNotReadableException ex) {
        return ProblemDetailFactory.criar(HttpStatus.BAD_REQUEST, "Corpo da requisição inválido ou campo com formato/tipo incorreto.");
    }

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthenticationException(AuthenticationException ex) {
        return ProblemDetailFactory.criar(HttpStatus.UNAUTHORIZED, "Credenciais inválidas.");
    }

    /** Mesmo código do 401 de sessão aberta de conta inativa, para o front mostrar uma única mensagem. */
    @ExceptionHandler(ContaInativaException.class)
    public ProblemDetail handleContaInativa(ContaInativaException ex) {
        ProblemDetail problemDetail = ProblemDetailFactory.criar(HttpStatus.UNAUTHORIZED,
            MotivoRecusaSessao.CONTA_INATIVA.detalhe());
        problemDetail.setProperty("codigo", MotivoRecusaSessao.CONTA_INATIVA.name());
        return problemDetail;
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex) {
        return ProblemDetailFactory.criar(HttpStatus.FORBIDDEN, "Acesso negado para este recurso.");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail handleMaxUploadSizeExceeded(MaxUploadSizeExceededException ex) {
        return ProblemDetailFactory.criar(HttpStatus.PAYLOAD_TOO_LARGE, "Arquivo excede o tamanho máximo permitido (5MB).");
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleGenericException(Exception ex) {
        log.error("Erro interno inesperado", ex);
        return ProblemDetailFactory.criar(HttpStatus.INTERNAL_SERVER_ERROR, "Erro interno inesperado.");
    }
}
