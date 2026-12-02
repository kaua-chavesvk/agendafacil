package br.com.agendafacil.shared.exception;

import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final ErroApi erro;

    public ApiException(HttpStatus status, ErroApi erro) {
        super(erro.mensagem());
        this.status = status;
        this.erro = erro;
    }

    public HttpStatus status() { return status; }

    public ErroApi erro() { return erro; }
}
