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
import org.testcontainers.containers.GenericContainer;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.SimpleMailMessage;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import jakarta.servlet.http.Cookie;

@SpringBootTest(properties = {"LEMBRETES_CHAVE=teste-interno", "app.lembretes.ativos=false"})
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
        registry.add("spring.mail.host", mailpit::getHost);
        registry.add("spring.mail.port", () -> mailpit.getMappedPort(1025));
        registry.add("JWT_SECRET", () -> Base64.getEncoder().encodeToString(CHAVE.getEncoded()));
        registry.add("JWT_TTL", () -> "PT1H");
    }

    @Container
    static final GenericContainer<?> mailpit =
        new GenericContainer<>("axllent/mailpit:v1.27.4").withExposedPorts(1025, 8025);

    @Autowired JavaMailSender smtp;

    @Test
    void confirmaEmailDaContaComCodigoEntregueAoMailpit() throws Exception {
        String email = "confirmacao@example.test";
        cadastrar("  " + email + "  ", "CLIENTE").andExpect(status().isAccepted());
        var cookie = entrar(email, SENHA).andReturn().getResponse().getCookie("agenda_sessao");
        String path = "/api/auth/verificacao-email";
        mvc.perform(post(path).cookie(cookie).header("X-Agenda-Request","1")).andExpect(status().isNoContent());
        mvc.perform(post(path).cookie(cookie).header("X-Agenda-Request","1")).andExpect(status().isTooManyRequests());
        var base = "http://" + mailpit.getHost() + ":" + mailpit.getMappedPort(8025) + "/api/v1/";
        try (var http = HttpClient.newHttpClient()) {
            var lista = http.send(HttpRequest.newBuilder(URI.create(base + "messages")).GET().build(), HttpResponse.BodyHandlers.ofString());
            var mensagens = json.readTree(lista.body()).get("messages");
            String id = java.util.stream.StreamSupport.stream(mensagens.spliterator(), false)
                .filter(m -> m.path("To").path(0).path("Address").asText().equals(email))
                .findFirst().orElseThrow().get("ID").asText();
            var emailRecebido = http.send(HttpRequest.newBuilder(URI.create(base + "message/" + id)).GET().build(), HttpResponse.BodyHandlers.ofString());
            var matcher = java.util.regex.Pattern.compile("[0-9a-f]{24}").matcher(json.readTree(emailRecebido.body()).get("Text").asText());
            assertThat(matcher.find()).isTrue();
            mvc.perform(post(path + "/confirmar").cookie(cookie).header("X-Agenda-Request","1")
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(java.util.Map.of("codigo",matcher.group()))))
                .andExpect(status().isNoContent());
        }
        mvc.perform(get("/api/auth/me").cookie(cookie)).andExpect(jsonPath("$.emailVerificado").value(true));
    }

    @Test
    void springEntregaMensagemAoMailpit() throws Exception {
        var msg = new SimpleMailMessage();
        msg.setFrom("agenda@example.test");
        msg.setTo("cliente@example.test");
        msg.setSubject("AgendaFacil CI");
        msg.setText("Verificação SMTP");
        smtp.send(msg);
        var uri = URI.create("http://" + mailpit.getHost() + ":" + mailpit.getMappedPort(8025) + "/api/v1/messages");
        try (var http = HttpClient.newHttpClient()) {
            var resposta = http.send(HttpRequest.newBuilder(uri).GET().build(),
                HttpResponse.BodyHandlers.ofString());
            assertThat(resposta.body()).contains("AgendaFacil CI");
        }
    }

    @Test
    void limitaTentativasDeLogin() throws Exception {
        for (int i = 0; i < 10; i++)
            entrar("limite@example.test", "incorreta").andExpect(status().isUnauthorized());
        entrar("limite@example.test", "incorreta").andExpect(status().isTooManyRequests());
    }

    @Test
    void disparoInternoExigeChaveEDistingueEnvioDesativado() throws Exception {
        mvc.perform(post("/api/interno/lembretes").header("X-Agenda-Request", "1"))
            .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/interno/lembretes").header("X-Agenda-Request", "1")
            .header("Authorization", "Bearer teste-interno")).andExpect(status().isServiceUnavailable());
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder senhas;

    @Test
    void cadastraComHashEConsultaContaComJwt() throws Exception {
        cadastrar("Ana@Example.test", "CLIENTE")
            .andExpect(status().isAccepted());
        var conta = usuarios.findByEmail("ana@example.test").orElseThrow();
        assertThat(conta.getSenhaHash()).isNotEqualTo(SENHA);
        assertThat(senhas.matches(SENHA, conta.getSenhaHash())).isTrue();

        var resposta = entrar("ANA@example.test", SENHA)
            .andExpect(status().isNoContent())
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
            .andReturn();
        var cookie = resposta.getResponse().getCookie("agenda_sessao");
        assertThat(cookie.isHttpOnly()).isTrue();
        mvc.perform(get("/api/auth/me").cookie(cookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.nome").value("Ana Silva"))
            .andExpect(jsonPath("$.email").value("ana@example.test"));
        mvc.perform(post("/api/auth/logout").cookie(cookie)).andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/logout").header("X-Agenda-Request", "1").cookie(cookie)).andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").cookie(cookie)).andExpect(status().isUnauthorized());
    }

    @Test
    void rejeitaEmailDuplicadoMesmoComOutraCapitalizacao() throws Exception {
        cadastrar("Outra@Example.test", "PROFISSIONAL").andExpect(status().isAccepted());
        cadastrar("outra@example.test", "CLIENTE").andExpect(status().isAccepted());
        assertThat(usuarios.findByEmail("outra@example.test").orElseThrow().getPerfil().name()).isEqualTo("PROFISSIONAL");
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
        cadastrar("login@example.test", "CLIENTE").andExpect(status().isAccepted());
        for (String email : new String[] {"login@example.test", "ausente@example.test"}) {
            entrar(email, "senha-errada")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("CREDENCIAIS_INVALIDAS"));
        }
    }

    @Test
    void protegeRotaDeTokensAusentesExpiradosOuComAssinaturaIncorreta() throws Exception {
        cadastrar("protegida@example.test", "CLIENTE").andExpect(status().isAccepted());
        Long id = usuarios.findByEmail("protegida@example.test").orElseThrow().getId();
        String expirado = token(id, Instant.now().minusSeconds(60), CHAVE);
        String outraChave = token(id, Instant.now().plusSeconds(60), Jwts.SIG.HS256.key().build());

        mvc.perform(get("/api/auth/me"))
            .andExpect(status().isUnauthorized());
        for (String token : new String[] {"invalido", expirado, outraChave}) {
            mvc.perform(get("/api/auth/me").cookie(new Cookie("agenda_sessao", token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NAO_AUTENTICADO"));
        }
    }

    private ResultActions cadastrar(String email, String perfil) throws Exception {
        return mvc.perform(post("/api/auth/registro").header("X-Agenda-Request", "1").contentType(MediaType.APPLICATION_JSON).content("""
            {"nome":" Ana Silva ","email":"%s","senha":"%s","perfil":"%s"}
            """.formatted(email, SENHA, perfil)));
    }

    private ResultActions entrar(String email, String senha) throws Exception {
        return mvc.perform(post("/api/auth/login").header("X-Agenda-Request", "1").contentType(MediaType.APPLICATION_JSON).content("""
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
