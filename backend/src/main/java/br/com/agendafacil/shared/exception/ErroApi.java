package br.com.agendafacil.shared.exception;

import java.util.Map;

public record ErroApi(String codigo, String mensagem, Map<String, String> campos) {
    public ErroApi(String codigo, String mensagem) {
        this(codigo, mensagem, Map.of());
    }
}
