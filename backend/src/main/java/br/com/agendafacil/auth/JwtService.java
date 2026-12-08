package br.com.agendafacil.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class JwtService {
    private static final String EMISSOR = "agendafacil";

    private final JdbcTemplate db;
    private final SecretKey chave;
    private final Duration duracao;
    private final JwtParser parser;

    public JwtService(@Value("${app.jwt.secret}") String segredo, @Value("${app.jwt.ttl}") Duration duracao, JdbcTemplate db) {
        this.db = db;
        if (duracao.toSeconds() < 1) {
            throw new IllegalArgumentException("A duração do JWT deve ser de pelo menos um segundo.");
        }
        this.chave = Keys.hmacShaKeyFor(Decoders.BASE64.decode(segredo));
        this.duracao = duracao;
        this.parser = Jwts.parser().verifyWith(chave).requireIssuer(EMISSOR).build();
    }

    AuthDtos.Sessao emitir(Long usuarioId) {
        Instant agora = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        var id = UUID.randomUUID();
        db.update("DELETE FROM sessao WHERE expira <= now()");
        db.update("INSERT INTO sessao(chave, usuario_id, expira) VALUES (?, ?, ?)", id, usuarioId,
            java.sql.Timestamp.from(agora.plus(duracao)));
        return assinar(usuarioId, id, agora);
    }

    Instant expiracao(String token) {
        return parser.parseSignedClaims(token).getPayload().getExpiration().toInstant();
    }

    record SessaoAtiva(Instant criadaEm, Instant expiraEm, boolean atual) {}

    List<SessaoAtiva> listar(Long usuarioId, String token) {
        var atual = UUID.fromString(parser.parseSignedClaims(token).getPayload().getId());
        return db.query("""
            SELECT criada_em, expira, chave=? AS atual FROM sessao
            WHERE usuario_id=? AND expira>now() ORDER BY atual DESC, expira DESC
            """, (rs,i) -> {
                var criada = rs.getTimestamp(1);
                return new SessaoAtiva(criada == null ? null : criada.toInstant(), rs.getTimestamp(2).toInstant(), rs.getBoolean(3));
            }, atual, usuarioId);
    }

    void revogarTodas(Long usuarioId) {
        db.update("DELETE FROM sessao WHERE usuario_id=?", usuarioId);
    }

    @Transactional
    public AuthDtos.Sessao renovar(String token) {
        var claims = parser.parseSignedClaims(token).getPayload();
        var id = UUID.fromString(claims.getId());
        Instant agora = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        int alteradas = db.update("UPDATE sessao SET expira=? WHERE chave=? AND expira>now()",
            java.sql.Timestamp.from(agora.plus(duracao)), id);
        if (alteradas == 0) throw new br.com.agendafacil.shared.exception.ApiException(
            org.springframework.http.HttpStatus.UNAUTHORIZED,
            new br.com.agendafacil.shared.exception.ErroApi("NAO_AUTENTICADO", "Entre novamente."));
        return assinar(Long.valueOf(claims.getSubject()), id, agora);
    }

    private AuthDtos.Sessao assinar(Long usuarioId, UUID id, Instant agora) {
        String token = Jwts.builder()
            .id(id.toString())
            .issuer(EMISSOR)
            .subject(usuarioId.toString())
            .issuedAt(Date.from(agora))
            .expiration(Date.from(agora.plusSeconds(duracao.toSeconds())))
            .signWith(chave)
            .compact();
        return new AuthDtos.Sessao(token, "Bearer", duracao.toSeconds());
    }

    public Long verificar(String token) {
        Claims claims = parser.parseSignedClaims(token).getPayload();
        if (claims.getExpiration() == null) {
            throw new JwtException("O token não possui data de expiração.");
        }
        if (claims.getId() == null) return null;
        var id = UUID.fromString(claims.getId());
        return db.query("SELECT usuario_id FROM sessao WHERE chave = ? AND expira > now()",
            (rs, row) -> rs.getLong(1), id).stream().findFirst().orElse(null);
    }

    void revogar(String token) {
        var claims = parser.parseSignedClaims(token).getPayload();
        db.update("DELETE FROM sessao WHERE chave = ?", UUID.fromString(claims.getId()));
    }
}
