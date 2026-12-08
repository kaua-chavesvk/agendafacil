package br.com.agendafacil.auth;

import br.com.agendafacil.shared.exception.ApiException;
import br.com.agendafacil.shared.exception.ErroApi;
import br.com.agendafacil.usuario.Perfil;
import br.com.agendafacil.usuario.Usuario;
import br.com.agendafacil.usuario.UsuarioRepository;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private final UsuarioRepository usuarios;
    private final PasswordEncoder senhas;
    private final JwtService jwt;
    private final String hashParaUsuarioAusente;

    public AuthService(UsuarioRepository usuarios, PasswordEncoder senhas, JwtService jwt) {
        this.usuarios = usuarios;
        this.senhas = senhas;
        this.jwt = jwt;
        this.hashParaUsuarioAusente = senhas.encode("conta-ausente-agendafacil");
    }

    static void validarNovaSenha(String senha, String nome, String email) {
        if (limiteDaSenhaExcedido(senha)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, new ErroApi(
                "VALIDACAO", "Revise os dados informados.",
                Map.of("senha", "Use uma senha de até 72 bytes.")
            ));
        }
        String normalizada = senha.strip().toLowerCase(Locale.ROOT);
        if (normalizada.equals(nome.strip().toLowerCase(Locale.ROOT)) || normalizada.equals(normalizarEmail(email))
                || java.util.Set.of("12345678", "123456789", "1234567890", "password", "password123",
                    "qwerty123", "senha123", "12345678910").contains(normalizada)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, new ErroApi("VALIDACAO", "Escolha outra senha.",
                Map.of("senha", "Evite senhas comuns, seu nome e seu e-mail.")));
        }
    }

    void registrar(AuthDtos.Registro registro) {
        validarNovaSenha(registro.senha(), registro.nome(), registro.email());
        Usuario usuario = new Usuario(
            registro.nome().strip(), normalizarEmail(registro.email()), senhas.encode(registro.senha()),
            Perfil.valueOf(registro.perfil().name())
        );
        try {
            usuarios.saveAndFlush(usuario);
        } catch (DataIntegrityViolationException exception) {
            if (exception.getCause() instanceof ConstraintViolationException violacao
                && "uq_usuario_email".equals(violacao.getConstraintName())) {
                return;
            }
            throw exception;
        }
    }

    @Transactional
    public AuthDtos.Sessao entrar(AuthDtos.Login login) {
        if (limiteDaSenhaExcedido(login.senha())) {
            throw credenciaisInvalidas();
        }
        var usuario = usuarios.buscarParaLogin(normalizarEmail(login.email()));
        String hash = usuario.map(Usuario::getSenhaHash).orElse(hashParaUsuarioAusente);
        boolean senhaCorreta = senhas.matches(login.senha(), hash);
        if (!senhaCorreta || usuario.isEmpty()) {
            throw credenciaisInvalidas();
        }
        return jwt.emitir(usuario.orElseThrow().getId());
    }

    private static String normalizarEmail(String email) {
        return email.toLowerCase(Locale.ROOT);
    }

    private static boolean limiteDaSenhaExcedido(String senha) {
        return senha.getBytes(StandardCharsets.UTF_8).length > 72;
    }

    private static ApiException credenciaisInvalidas() {
        return new ApiException(HttpStatus.UNAUTHORIZED,
            new ErroApi("CREDENCIAIS_INVALIDAS", "E-mail ou senha incorretos."));
    }
}
