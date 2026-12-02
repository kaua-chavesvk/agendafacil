package br.com.agendafacil.shared.config;

import br.com.agendafacil.auth.JwtService;
import br.com.agendafacil.usuario.UsuarioRepository;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

final class JwtFilter extends OncePerRequestFilter {
    private final JwtService jwt;
    private final UsuarioRepository usuarios;

    JwtFilter(JwtService jwt, UsuarioRepository usuarios) {
        this.jwt = jwt;
        this.usuarios = usuarios;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            Long id = verificar(header.substring(7));
            if (id != null) {
                usuarios.findById(id).ifPresent(usuario -> {
                    var autoridade = new SimpleGrantedAuthority("ROLE_" + usuario.getPerfil().name());
                    var autenticacao = UsernamePasswordAuthenticationToken.authenticated(
                        usuario, null, List.of(autoridade)
                    );
                    var contexto = SecurityContextHolder.createEmptyContext();
                    contexto.setAuthentication(autenticacao);
                    SecurityContextHolder.setContext(contexto);
                });
            }
        }
        chain.doFilter(request, response);
    }

    private Long verificar(String token) {
        try {
            return jwt.verificar(token);
        } catch (JwtException | IllegalArgumentException exception) {
            return null;
        }
    }
}
