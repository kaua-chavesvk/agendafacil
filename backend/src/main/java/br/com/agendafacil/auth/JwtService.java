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
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class JwtService {
    private static final String EMISSOR = "agendafacil";

    private final SecretKey chave;
    private final Duration duracao;
    private final JwtParser parser;

    public JwtService(@Value("${app.jwt.secret}") String segredo, @Value("${app.jwt.ttl}") Duration duracao) {
        if (duracao.toSeconds() < 1) {
            throw new IllegalArgumentException("A duração do JWT deve ser de pelo menos um segundo.");
        }
        this.chave = Keys.hmacShaKeyFor(Decoders.BASE64.decode(segredo));
        this.duracao = duracao;
        this.parser = Jwts.parser().verifyWith(chave).requireIssuer(EMISSOR).build();
    }

    AuthDtos.Sessao emitir(Long usuarioId) {
        Instant agora = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        String token = Jwts.builder()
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
        return Long.valueOf(claims.getSubject());
    }
}
