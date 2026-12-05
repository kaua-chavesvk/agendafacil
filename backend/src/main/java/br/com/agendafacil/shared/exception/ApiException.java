package br.com.agendafacil.shared.exception;

import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final ErroApi erro;

    private final Integer retryAfter;

    public ApiException(HttpStatus status, ErroApi erro) {
        this(status, erro, null);
    }

    public ApiException(HttpStatus status, ErroApi erro, Integer retryAfter) {
        super(erro.mensagem());
        this.retryAfter = retryAfter;
        this.status = status;
        this.erro = erro;
    }

    public HttpStatus status() { return status; }

    public Integer retryAfter() { return retryAfter; }

    public ErroApi erro() { return erro; }
}
