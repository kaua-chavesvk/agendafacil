package br.com.agendafacil.profissional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import jakarta.servlet.http.Cookie;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@org.springframework.test.annotation.DirtiesContext(classMode = org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
abstract class IntegracaoApi {
    static final String BASE = "/api/profissionais";
    static final String ME = BASE + "/me";
    static final String SERVICO = """
        {"nome":"Consulta","duracaoMinutos":45,"preco":99.90}
        """;
    static final String BLOQUEIO = """
        {"inicio":"2027-01-12T12:00:00Z","fim":"2027-01-12T13:00:00Z","motivo":"Almoço"}
        """;

    @Container @ServiceConnection
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @DynamicPropertySource
    static void configurar(DynamicPropertyRegistry props) {
        var chave = Base64.getEncoder().encodeToString(Jwts.SIG.HS256.key().build().getEncoded());
        props.add("JWT_SECRET", () -> chave);
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired org.springframework.jdbc.core.JdbcTemplate db;

    protected ResultActions chamar(String token, MockHttpServletRequestBuilder req) throws Exception {
        return mvc.perform(req.cookie(new Cookie("agenda_sessao", token)).header("X-Agenda-Request", "1").contentType(MediaType.APPLICATION_JSON));
    }

    protected JsonNode corpo(ResultActions resultado) throws Exception {
        return json.readTree(resultado.andReturn().getResponse().getContentAsByteArray());
    }

    protected String conta(String perfil) throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        var registro = Map.of("nome", "Titular", "email", email, "senha", "s3nha-teste", "perfil", perfil);
        mvc.perform(post("/api/auth/registro").header("X-Agenda-Request", "1").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsBytes(registro))).andExpect(status().isAccepted());
        return mvc.perform(post("/api/auth/login").header("X-Agenda-Request", "1").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsBytes(Map.of("email",email,"senha","s3nha-teste"))))
            .andExpect(status().isNoContent()).andReturn().getResponse().getCookie("agenda_sessao").getValue();
    }

    protected long publicar(String token) throws Exception {
        return corpo(chamar(token, put(ME).content("""
            {"especialidade":"Fisioterapia","bio":"Atendimento individual."}
            """)).andExpect(status().isOk())).get("id").asLong();
    }

}
