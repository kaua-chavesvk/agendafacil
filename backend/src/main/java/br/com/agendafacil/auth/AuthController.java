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
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.http.ResponseCookie;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;

    private final JwtService jwt;
    private final LimiteAuth limite;
    private final boolean seguro;

    public AuthController(AuthService auth, JwtService jwt, LimiteAuth limite,
        @Value("${app.cookie-secure:true}") boolean seguro) {
        this.jwt = jwt;
        this.limite = limite;
        this.seguro = seguro;
        this.auth = auth;
    }

    @PostMapping("/registro")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void registrar(@Valid @RequestBody AuthDtos.Registro registro, HttpServletRequest req) {
        limite.consumir("registro", registro.email(), origem(req));
        auth.registrar(registro);
    }

    @PostMapping("/login")
    ResponseEntity<Void> entrar(@Valid @RequestBody AuthDtos.Login login, HttpServletRequest req) {
        var tentativa = limite.consumir("login", login.email(), origem(req));
        var sessao = auth.entrar(login);
        limite.liberar(tentativa);
        return cookie(sessao.token(), sessao.expiraEmSegundos());
    }

    private static final java.util.concurrent.atomic.AtomicBoolean origemRegistrada = new java.util.concurrent.atomic.AtomicBoolean();

    static String origem(HttpServletRequest req) {
        String ip = req.getHeader("x-vercel-forwarded-for");
        boolean vercel = "1".equals(System.getenv("VERCEL")) || "true".equals(System.getenv("AGENDA_PROXY_VERCEL"));
        if (vercel && ip != null && ip.matches("[0-9a-fA-F:.]{2,45}")) {
            if (origemRegistrada.compareAndSet(false, true))
                org.slf4j.LoggerFactory.getLogger(AuthController.class)
                    .info("Limite de acesso usa IP da Vercel. Difere do endereço da conexão: {}", !ip.equals(req.getRemoteAddr()));
            return ip;
        }
        return req.getRemoteAddr();
    }

    @PostMapping("/logout")
    ResponseEntity<Void> sair(@CookieValue("agenda_sessao") String token) {
        jwt.revogar(token);
        return cookie("", 0);
    }

    private ResponseEntity<Void> cookie(String valor, long segundos) {
        var cookie = ResponseCookie.from("agenda_sessao", valor)
            .path("/api").httpOnly(true).sameSite("Strict").secure(seguro).maxAge(segundos).build();
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore())
            .header("Set-Cookie", cookie.toString()).build();
    }

    @GetMapping("/sessoes")
    java.util.List<JwtService.SessaoAtiva> sessoes(@AuthenticationPrincipal Usuario usuario, @CookieValue("agenda_sessao") String token) {
        return jwt.listar(usuario.getId(), token);
    }

    @PostMapping("/sair-de-todas")
    ResponseEntity<Void> sairDeTodas(@AuthenticationPrincipal Usuario usuario) {
        jwt.revogarTodas(usuario.getId());
        return cookie("", 0);
    }

    @PostMapping("/renovar")
    ResponseEntity<Void> renovar(@CookieValue("agenda_sessao") String token) {
        var renovada = jwt.renovar(token);
        return cookie(renovada.token(), renovada.expiraEmSegundos());
    }

    @GetMapping("/me")
    AuthDtos.Conta consultarConta(@AuthenticationPrincipal Usuario usuario, @CookieValue("agenda_sessao") String token) {
        return AuthDtos.Conta.de(usuario, jwt.expiracao(token));
    }
}
