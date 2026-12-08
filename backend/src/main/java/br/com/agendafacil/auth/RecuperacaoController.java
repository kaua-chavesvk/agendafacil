package br.com.agendafacil.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
class RecuperacaoController {
    private final RecuperacaoSenha recuperacao;
    private final LimiteAuth limite;

    RecuperacaoController(RecuperacaoSenha recuperacao, LimiteAuth limite) {
        this.recuperacao = recuperacao;
        this.limite = limite;
    }

    record Solicitacao(@NotBlank @Email @Size(max = 254) String email) {}
    record Redefinicao(@NotNull @Pattern(regexp = "[0-9a-f]{64}") String token,
                       @NotBlank @Size(min = 8, max = 72) String senha) {}

    @PostMapping("/esqueci-senha")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void solicitar(@Valid @RequestBody Solicitacao dados, HttpServletRequest req) {
        String email = dados.email().strip().toLowerCase(Locale.ROOT);
        limite.consumir("recuperacao", email, AuthController.origem(req));
        try {
            recuperacao.enviar(email);
        } catch (MailException falha) {
            // A falha de entrega também pode ser específica de um destinatário.
            LoggerFactory.getLogger(getClass()).warn("SMTP rejeitou o envio de recuperação ({})",
                falha.getClass().getSimpleName());
        }
    }

    @PostMapping("/redefinir-senha")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void redefinir(@Valid @RequestBody Redefinicao dados, HttpServletRequest req) {
        limite.consumir("redefinir", dados.token(), AuthController.origem(req));
        recuperacao.redefinir(dados.token(), dados.senha());
    }
}
