package br.com.agendafacil.auth;

import br.com.agendafacil.shared.exception.ApiException;
import br.com.agendafacil.shared.exception.ErroApi;
import br.com.agendafacil.usuario.Usuario;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/verificacao-email")
public class VerificacaoEmailController {
    private final JdbcTemplate db;
    private final CorreioDaConta smtp;
    private final String remetente;
    private final LimiteAuth limite;
    private final SecureRandom random = new SecureRandom();
    public VerificacaoEmailController(JdbcTemplate db, CorreioDaConta smtp, LimiteAuth limite,
            @Value("${app.lembretes.remetente}") String remetente) {
        this.limite = limite;
        this.db=db; this.smtp=smtp; this.remetente=remetente;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void solicitar(@AuthenticationPrincipal Usuario usuario) {
        var verificado=db.queryForObject("SELECT email_verificado FROM usuario WHERE id=? FOR UPDATE",Boolean.class,usuario.getId());
        if (Boolean.TRUE.equals(verificado)) return;
        byte[] bytes=new byte[12];
        random.nextBytes(bytes);
        var codigo=HexFormat.of().formatHex(bytes);
        int salvo=db.update("""
            INSERT INTO verificacao_email(usuario_id,codigo_hash,expira_em) VALUES (?,?,now()+interval '20 minutes')
            ON CONFLICT(usuario_id) DO UPDATE SET codigo_hash=excluded.codigo_hash, criado_em=now(), expira_em=excluded.expira_em
            WHERE verificacao_email.criado_em <= now()-interval '15 minutes'
            """,usuario.getId(),hash(codigo));
        if(salvo==0) throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,new ErroApi("AGUARDE_REENVIO","Aguarde 15 minutos antes de solicitar outro código."));
        var sender=smtp.disponivel();
        var msg=new SimpleMailMessage();
        msg.setFrom(remetente);
        msg.setTo(usuario.getEmail());
        msg.setSubject("Confirme seu e-mail no AgendaFácil");
        msg.setText("Cole este código em Minha conta nos próximos 20 minutos para receber lembretes: "+codigo);
        try {
            sender.send(msg);
        } catch(MailException e) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,new ErroApi("ENVIO_INDISPONIVEL","O envio do código está indisponível. Tente mais tarde."));
        }
    }

    public record Confirmacao(String codigo) {}
    @PostMapping("/confirmar")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmar(@AuthenticationPrincipal Usuario usuario,@RequestBody Confirmacao dados,
            jakarta.servlet.http.HttpServletRequest req) {
        limite.consumir("confirmar-email", usuario.getId().toString(), AuthController.origem(req));
        var verificado=db.queryForObject("SELECT email_verificado FROM usuario WHERE id=? FOR UPDATE",Boolean.class,usuario.getId());
        if(Boolean.TRUE.equals(verificado)) return;
        if(dados.codigo()==null || !dados.codigo().matches("[0-9a-f]{24}") ||
            db.update("DELETE FROM verificacao_email WHERE usuario_id=? AND codigo_hash=? AND expira_em>now()",
                usuario.getId(),hash(dados.codigo()))!=1)
            throw new ApiException(HttpStatus.BAD_REQUEST,new ErroApi("CODIGO_INVALIDO","Código inválido ou expirado."));
        db.update("UPDATE usuario SET email_verificado=true WHERE id=?",usuario.getId());
    }

    private static String hash(String valor) {
        try {return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.US_ASCII)));}
        catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
}
