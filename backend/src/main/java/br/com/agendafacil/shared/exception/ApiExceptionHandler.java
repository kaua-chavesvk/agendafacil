package br.com.agendafacil.shared.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.slf4j.LoggerFactory;
import org.slf4j.Logger;
import org.springframework.web.ErrorResponse;
import org.springframework.beans.TypeMismatchException;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErroApi> tratarInesperado(Exception exception) {
        if (exception instanceof ErrorResponse erro) {
            return ResponseEntity.status(erro.getStatusCode()).headers(erro.getHeaders())
                .body(new ErroApi("ERRO_HTTP", "Não foi possível processar a solicitação."));
        }
        if (exception instanceof TypeMismatchException)
            return ResponseEntity.badRequest().body(new ErroApi("VALIDACAO", "Parâmetro inválido."));
        log.error("Falha ao processar solicitação", exception);
        return ResponseEntity.internalServerError().body(new ErroApi("ERRO_INTERNO", "Erro interno do servidor."));
    }

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    ResponseEntity<ErroApi> tratarIntegridade(org.springframework.dao.DataIntegrityViolationException e) {
        if (e.getMostSpecificCause() instanceof java.sql.SQLException sql && "23503".equals(sql.getSQLState()))
            return ResponseEntity.status(409).body(new ErroApi("REGISTRO_VINCULADO", "O registro tem vínculos e deve ser preservado."));
        return tratarInesperado(e);
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ErroApi> tratarApi(ApiException exception) {
        var resposta = ResponseEntity.status(exception.status());
        if (exception.retryAfter() != null) resposta.header("Retry-After", exception.retryAfter().toString());
        return resposta.body(exception.erro());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErroApi> tratarValidacao(MethodArgumentNotValidException exception) {
        Map<String, String> campos = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors()
            .forEach(erro -> campos.putIfAbsent(erro.getField(), erro.getDefaultMessage()));
        return ResponseEntity.badRequest()
            .body(new ErroApi("VALIDACAO", "Revise os dados informados.", campos));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErroApi> tratarCorpoInvalido() {
        return ResponseEntity.badRequest()
            .body(new ErroApi("CORPO_INVALIDO", "Os dados da solicitação são inválidos."));
    }
}
