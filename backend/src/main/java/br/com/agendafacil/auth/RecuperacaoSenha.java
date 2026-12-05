package br.com.agendafacil.auth;

import br.com.agendafacil.shared.exception.ApiException;
import br.com.agendafacil.shared.exception.ErroApi;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class RecuperacaoSenha {
    private final JdbcTemplate db;
    private final JwtService sessoes;
    private final PasswordEncoder senhas;
    private final ObjectProvider<JavaMailSender> smtp;
    private final String remetente;
    private final String urlPublica;
    private final SecureRandom random = new SecureRandom();

    RecuperacaoSenha(JdbcTemplate db, JwtService sessoes, PasswordEncoder senhas, ObjectProvider<JavaMailSender> smtp,
                     @Value("${app.lembretes.remetente}") String remetente,
                     @Value("${app.url-publica:}") String urlPublica) {
        this.db = db;
        this.sessoes = sessoes;
        this.senhas = senhas;
        this.smtp = smtp;
        this.remetente = remetente;
        this.urlPublica = urlPublica.replaceAll("/+$", "");
    }

    @Transactional
    public void enviar(String email) {
        var sender = smtp.getIfAvailable();
        if (sender == null) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
            new ErroApi("ENVIO_INDISPONIVEL", "A recuperação por e-mail está indisponível. Tente mais tarde."));
        var ids = db.query("SELECT id FROM usuario WHERE email=? FOR UPDATE", (rs,i) -> rs.getLong(1), email);
        if (ids.isEmpty()) return;
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = HexFormat.of().formatHex(bytes);
        db.update("""
            INSERT INTO recuperacao_senha(usuario_id, token_hash, expira) VALUES (?,?,now()+interval '30 minutes')
            ON CONFLICT(usuario_id) DO UPDATE SET token_hash=excluded.token_hash, expira=excluded.expira
            """, ids.getFirst(), hash(token));
        var msg = new SimpleMailMessage();
        msg.setTo(email);
        msg.setFrom(remetente);
        msg.setSubject("Redefina sua senha no AgendaFácil");
        String link = urlPublica.isEmpty() ? "" : "\n\nAbrir o AgendaFácil: " + urlPublica + "/redefinir-senha#" + token;
        msg.setText("Use este código na tela de nova senha em até 30 minutos:\n" + token + link
            + "\n\nSe você não solicitou a alteração, pode ignorar esta mensagem.");
        sender.send(msg);
    }

    @Transactional
    public void redefinir(String token, String senha) {
        String hash = hash(token);
        record Conta(long id, String nome, String email) {}
        var contas = db.query("""
            SELECT u.id,u.nome,u.email FROM usuario u JOIN recuperacao_senha r ON u.id=r.usuario_id
            WHERE r.token_hash=? AND r.expira>now() FOR UPDATE OF u
            """, (rs,i) -> new Conta(rs.getLong(1), rs.getString(2), rs.getString(3)), hash);
        if (contas.isEmpty()) throw invalido();
        var conta = contas.getFirst();
        AuthService.validarNovaSenha(senha, conta.nome(), conta.email());
        if (db.update("DELETE FROM recuperacao_senha WHERE usuario_id=? AND token_hash=? AND expira>now()",
            conta.id(), hash) != 1) throw invalido();
        db.update("UPDATE usuario SET senha_hash=? WHERE id=?", senhas.encode(senha), conta.id());
        sessoes.revogarTodas(conta.id());
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ApiException invalido() {
        return new ApiException(HttpStatus.BAD_REQUEST, new ErroApi("CODIGO_INVALIDO", "Código inválido ou expirado. Solicite outro."));
    }
}
