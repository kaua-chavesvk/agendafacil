package br.com.agendafacil.auth;

import br.com.agendafacil.usuario.Usuario;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/registro")
    @ResponseStatus(HttpStatus.CREATED)
    AuthDtos.Conta registrar(@Valid @RequestBody AuthDtos.Registro registro) {
        return auth.registrar(registro);
    }

    @PostMapping("/login")
    ResponseEntity<AuthDtos.Sessao> entrar(@Valid @RequestBody AuthDtos.Login login) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(auth.entrar(login));
    }

    @GetMapping("/me")
    AuthDtos.Conta consultarConta(@AuthenticationPrincipal Usuario usuario) {
        return AuthDtos.Conta.de(usuario);
    }
}
