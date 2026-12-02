package br.com.agendafacil.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.agendafacil.usuario.UsuarioRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AuthIntegrationTest {
    private static final String SENHA = "minha-senha-21";
    private static final SecretKey CHAVE = Jwts.SIG.HS256.key().build();

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("JWT_SECRET", () -> Base64.getEncoder().encodeToString(CHAVE.getEncoded()));
        registry.add("JWT_TTL", () -> "PT1H");
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder senhas;

    @Test
    void cadastraComHashEConsultaContaComJwt() throws Exception {
        cadastrar("Ana@Example.test", "CLIENTE")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.email").value("ana@example.test"))
            .andExpect(jsonPath("$.perfil").value("CLIENTE"))
            .andExpect(jsonPath("$.senhaHash").doesNotExist());
        var conta = usuarios.findByEmail("ana@example.test").orElseThrow();
        assertThat(conta.getSenhaHash()).isNotEqualTo(SENHA);
        assertThat(senhas.matches(SENHA, conta.getSenhaHash())).isTrue();

        var resposta = entrar("ANA@example.test", SENHA)
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
            .andExpect(jsonPath("$.tipo").value("Bearer"))
            .andExpect(jsonPath("$.expiraEmSegundos").value(3600))
            .andReturn();
        String token = json.readTree(resposta.getResponse().getContentAsByteArray()).get("token").asText();
        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.nome").value("Ana Silva"))
            .andExpect(jsonPath("$.email").value("ana@example.test"));
    }

    @Test
    void rejeitaEmailDuplicadoMesmoComOutraCapitalizacao() throws Exception {
        cadastrar("Outra@Example.test", "PROFISSIONAL")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.perfil").value("PROFISSIONAL"));
        cadastrar("outra@example.test", "CLIENTE")
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("EMAIL_EM_USO"));
    }

    @Test
    void rejeitaPerfilAdminEValidaCampos() throws Exception {
        cadastrar("admin@example.test", "ADMIN")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.codigo").value("CORPO_INVALIDO"));
        cadastrar("email-invalido", "CLIENTE")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.campos.email").isString());
    }

    @Test
    void respondeDaMesmaFormaParaSenhaErradaEContaAusente() throws Exception {
        cadastrar("login@example.test", "CLIENTE").andExpect(status().isCreated());
        for (String email : new String[] {"login@example.test", "ausente@example.test"}) {
            entrar(email, "senha-errada")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("CREDENCIAIS_INVALIDAS"));
        }
    }

    @Test
    void protegeRotaDeTokensAusentesExpiradosOuComAssinaturaIncorreta() throws Exception {
        cadastrar("protegida@example.test", "CLIENTE").andExpect(status().isCreated());
        Long id = usuarios.findByEmail("protegida@example.test").orElseThrow().getId();
        String expirado = token(id, Instant.now().minusSeconds(60), CHAVE);
        String outraChave = token(id, Instant.now().plusSeconds(60), Jwts.SIG.HS256.key().build());

        mvc.perform(get("/api/auth/me"))
            .andExpect(status().isUnauthorized())
            .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
        for (String token : new String[] {"invalido", expirado, outraChave}) {
            mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NAO_AUTENTICADO"));
        }
    }

    private ResultActions cadastrar(String email, String perfil) throws Exception {
        return mvc.perform(post("/api/auth/registro").contentType(MediaType.APPLICATION_JSON).content("""
            {"nome":" Ana Silva ","email":"%s","senha":"%s","perfil":"%s"}
            """.formatted(email, SENHA, perfil)));
    }

    private ResultActions entrar(String email, String senha) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
            {"email":"%s","senha":"%s"}
            """.formatted(email, senha)));
    }

    private static String token(Long id, Instant expiracao, SecretKey chave) {
        return Jwts.builder()
            .issuer("agendafacil")
            .subject(id.toString())
            .expiration(Date.from(expiracao))
            .signWith(chave)
            .compact();
    }
}
