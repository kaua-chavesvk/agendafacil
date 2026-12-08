package br.com.agendafacil.shared.config;

import br.com.agendafacil.auth.JwtService;
import br.com.agendafacil.shared.exception.ErroApi;
import br.com.agendafacil.usuario.UsuarioRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder(@Value("${app.bcrypt-custo:12}") int custo) {
        return new BCryptPasswordEncoder(custo);
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwt,
        UsuarioRepository usuarios, ObjectMapper json,
        @Value("${springdoc.swagger-ui.enabled:false}") boolean documentacaoAtiva) throws Exception {
        return http
            .csrf(csrf -> csrf.requireCsrfProtectionMatcher(req ->
                !Set.of("GET", "HEAD", "OPTIONS").contains(req.getMethod())
                && !"1".equals(req.getHeader("X-Agenda-Request"))))
            .requestCache(AbstractHttpConfigurer::disable)
            .sessionManagement(sessao -> sessao.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(rotas -> {
                if (documentacaoAtiva) {
                    rotas.requestMatchers(HttpMethod.GET, "/api/docs", "/api/swagger-ui/**", "/api/openapi",
                        "/api/openapi/**", "/api/openapi.yaml").permitAll();
                }
                rotas.requestMatchers(HttpMethod.GET, "/api/health").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/interno/lembretes", "/api/auth/registro", "/api/auth/login",
                    "/api/auth/esqueci-senha", "/api/auth/redefinir-senha").permitAll()
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers("/api/profissionais/me", "/api/profissionais/me/**").hasRole("PROFISSIONAL")
                .anyRequest().authenticated();
            })
            .exceptionHandling(erros -> erros
                .authenticationEntryPoint((request, response, exception) -> {
                    escrever(json, response, 401,
                        new ErroApi("NAO_AUTENTICADO", "Entre para acessar esta página."));
                })
                .accessDeniedHandler((request, response, exception) -> escrever(json, response, 403,
                    new ErroApi("ACESSO_NEGADO", "Seu perfil não tem acesso a este recurso."))))
            .addFilterBefore(new JwtFilter(jwt, usuarios), UsernamePasswordAuthenticationFilter.class)
            .build();
    }

    private static void escrever(ObjectMapper json, HttpServletResponse response, int status, ErroApi erro)
        throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(response.getOutputStream(), erro);
    }
}
