package br.com.agendafacil.auth;

import br.com.agendafacil.shared.exception.ApiException;
import br.com.agendafacil.shared.exception.ErroApi;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
class CorreioDaConta {
    private final ObjectProvider<JavaMailSender> smtp;
    private final boolean faltaSenha;

    CorreioDaConta(ObjectProvider<JavaMailSender> smtp, @Value("${spring.mail.username:}") String usuario,
                   @Value("${spring.mail.password:}") String senha) {
        this.smtp = smtp;
        this.faltaSenha = !usuario.isBlank() && senha.isBlank();
    }

    JavaMailSender disponivel() {
        var sender = smtp.getIfAvailable();
        if (sender == null || faltaSenha)
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                new ErroApi("ENVIO_INDISPONIVEL", "O envio de e-mails está indisponível. Tente mais tarde."));
        return sender;
    }
}
