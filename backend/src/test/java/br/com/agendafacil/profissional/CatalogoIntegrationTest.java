package br.com.agendafacil.profissional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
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
class CatalogoIntegrationTest {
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

    private ResultActions chamar(String token, MockHttpServletRequestBuilder req) throws Exception {
        return mvc.perform(req.cookie(new Cookie("agenda_sessao", token)).header("X-Agenda-Request", "1").contentType(MediaType.APPLICATION_JSON));
    }

    private JsonNode corpo(ResultActions resultado) throws Exception {
        return json.readTree(resultado.andReturn().getResponse().getContentAsByteArray());
    }

    private String conta(String perfil) throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        var registro = Map.of("nome", "Titular", "email", email, "senha", "s3nha-teste", "perfil", perfil);
        mvc.perform(post("/api/auth/registro").header("X-Agenda-Request", "1").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsBytes(registro))).andExpect(status().isAccepted());
        return mvc.perform(post("/api/auth/login").header("X-Agenda-Request", "1").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsBytes(Map.of("email",email,"senha","s3nha-teste"))))
            .andExpect(status().isNoContent()).andReturn().getResponse().getCookie("agenda_sessao").getValue();
    }

    private long publicar(String token) throws Exception {
        return corpo(chamar(token, put(ME).content("""
            {"especialidade":"Fisioterapia","bio":"Atendimento individual."}
            """)).andExpect(status().isOk())).get("id").asLong();
    }

    @Container
    static final org.testcontainers.containers.GenericContainer<?> mailpit =
        new org.testcontainers.containers.GenericContainer<>("axllent/mailpit:v1.27.4").withExposedPorts(1025, 8025);

    @Autowired org.springframework.transaction.support.TransactionTemplate transacao;

    @Test
    void apenasUmClienteReservaEOHorarioVoltaAposCancelamento() throws Exception {
        String pro = conta("PROFISSIONAL");
        long id = publicar(pro);
        long servico = corpo(chamar(pro, post(ME + "/servicos").content(SERVICO))).get("id").asLong();
        var data = java.time.LocalDate.now().plusWeeks(2);
        chamar(pro, put(ME + "/disponibilidades").content(json.writeValueAsBytes(Map.of("faixas",
            java.util.List.of(Map.of("diaSemana", data.getDayOfWeek().getValue(), "horaInicio", "09:00", "horaFim", "10:00"))))))
            .andExpect(status().isOk());
        var inicio = data.atTime(9, 0).atZone(java.time.ZoneId.of("America/Sao_Paulo")).toInstant();
        byte[] pedido = json.writeValueAsBytes(Map.of("profissionalId", id, "servicoId", servico, "inicio", inicio));
        String rota = "/api/agendamentos";
        String primeiro = conta("CLIENTE");
        String segundo = conta("CLIENTE");
        var barreira = new java.util.concurrent.CyclicBarrier(2);
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var respostas = new java.util.ArrayList<java.util.concurrent.Future<Integer>>();
            for (String cliente : java.util.List.of(primeiro, segundo))
                respostas.add(executor.submit(() -> {
                    barreira.await(10, java.util.concurrent.TimeUnit.SECONDS);
                    return chamar(cliente, post(rota).content(pedido)).andReturn().getResponse().getStatus();
                }));
            assertThat(java.util.List.of(respostas.get(0).get(), respostas.get(1).get())).containsExactlyInAnyOrder(201, 409);
        }
        var lista = corpo(chamar(pro, get(rota + "/meus")).andExpect(status().isOk()));
        assertThat(lista.get("totalElements").asLong()).isOne();
        long reserva = lista.at("/content/0/id").asLong();
        byte[] parcial = json.writeValueAsBytes(Map.of("inicio", inicio.plusSeconds(1800), "fim", inicio.plusSeconds(3600), "motivo", "Pausa"));
        byte[] adjacente = json.writeValueAsBytes(Map.of("inicio", inicio.plusSeconds(2700), "fim", inicio.plusSeconds(3600), "motivo", "Pausa"));
        chamar(pro, post(ME + "/bloqueios").content(parcial)).andExpect(status().isConflict());
        long pausa = corpo(chamar(pro, post(ME + "/bloqueios").content(adjacente)).andExpect(status().isCreated())).get("id").asLong();
        chamar(pro, put(ME + "/bloqueios/" + pausa).content(parcial)).andExpect(status().isConflict());
        chamar(pro, put(ME + "/servicos/" + servico).content(SERVICO.replace("Consulta", "Retorno"))).andExpect(status().isOk());
        chamar(pro, get(rota + "/meus?grupo=PROXIMAS")).andExpect(jsonPath("$.content[0].servico").value("Consulta"));
        chamar(pro, delete(ME + "/servicos/" + servico)).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("SERVICO_COM_RESERVAS"));
        chamar(pro, delete(ME)).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PERFIL_COM_RESERVAS"));
        chamar(pro, patch(ME + "/servicos/" + servico + "/ativo?ativo=false")).andExpect(status().isNoContent());
        chamar(primeiro, get(BASE + "/" + id + "/servicos")).andExpect(jsonPath("$.content").isEmpty());
        chamar(pro, patch(ME + "/servicos/" + servico + "/ativo?ativo=true")).andExpect(status().isNoContent());
        String cancelar = rota + "/" + reserva + "/cancelar?versao=0";
        chamar(conta("CLIENTE"), patch(cancelar)).andExpect(status().isNotFound());
        chamar(pro, patch(cancelar)).andExpect(status().isNoContent());
        chamar(pro, patch(cancelar)).andExpect(status().isNoContent());
        long nova = corpo(chamar(primeiro, post(rota).content(pedido)).andExpect(status().isCreated())).get("id").asLong();
        chamar(pro, get(rota + "/meus?grupo=HISTORICO")).andExpect(jsonPath("$.content[0].id").value(reserva));
        var destino = inicio.plus(java.time.Duration.ofDays(14));
        var pedidoTroca = json.writeValueAsBytes(Map.of("inicio", destino,"versao",0));
        String troca = rota + "/" + nova + "/reagendar";
        chamar(segundo, patch(troca).content(pedidoTroca)).andExpect(status().isNotFound());
        chamar(pro, patch(troca).content(pedidoTroca)).andExpect(status().isForbidden());
        chamar(primeiro, patch(troca).content(json.writeValueAsBytes(Map.of("inicio", destino.plusSeconds(60),"versao",0))))
            .andExpect(status().isConflict());
        chamar(primeiro, get(rota + "/meus?grupo=PROXIMAS")).andExpect(jsonPath("$.content[0].inicio").value(inicio.toString()));
        chamar(pro, put(ME + "/servicos/" + servico).content(SERVICO.replace("99.90","150.00"))).andExpect(status().isOk());
        chamar(primeiro, patch(troca).content(pedidoTroca)).andExpect(status().isNoContent());
        chamar(pro, patch(rota + "/" + nova + "/cancelar?versao=0")).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("RESERVA_ALTERADA"));
        chamar(primeiro, patch(troca).content(pedidoTroca)).andExpect(status().isConflict());
        chamar(primeiro, get(rota + "/meus?grupo=PROXIMAS")).andExpect(jsonPath("$.content[0].inicio").value(destino.toString()))
            .andExpect(jsonPath("$.content[0].preco").value(99.9));
        chamar(primeiro, get(BASE + "?busca=fisio")).andExpect(jsonPath("$.totalElements").isNumber());
        chamar(primeiro, get(BASE + "?busca=especialidadeinexistente")).andExpect(jsonPath("$.totalElements").value(0));
        var indicadores = ME + "/indicadores?mes=" + java.time.YearMonth.from(destino.atZone(java.time.ZoneId.of("America/Sao_Paulo")));
        chamar(primeiro, get(indicadores)).andExpect(status().isForbidden());
        chamar(pro, get(ME + "/indicadores?mes=2026-13")).andExpect(status().isBadRequest());
        chamar(pro, get(indicadores)).andExpect(status().isOk())
            .andExpect(jsonPath("$.abertos").value(1)).andExpect(jsonPath("$.valorAberto").value(99.9))
            .andExpect(jsonPath("$.valorConcluido").value(0)).andExpect(jsonPath("$.semPreco").value(0));
        var outraData = data.plusWeeks(1).atTime(9,0).atZone(java.time.ZoneId.of("America/Sao_Paulo")).toInstant();
        byte[] outroPedido = json.writeValueAsBytes(Map.of("profissionalId", id, "servicoId", servico, "inicio", outraData));
        byte[] outroBloqueio = json.writeValueAsBytes(Map.of("inicio", outraData, "fim", outraData.plusSeconds(2700), "motivo", "Pausa"));
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var marcar = executor.submit(() -> {
                barreira.await(10, java.util.concurrent.TimeUnit.SECONDS);
                return chamar(primeiro, post(rota).content(outroPedido)).andReturn().getResponse();
            });
            var bloquear = executor.submit(() -> {
                barreira.await(10, java.util.concurrent.TimeUnit.SECONDS);
                return chamar(pro, post(ME + "/bloqueios").content(outroBloqueio)).andReturn().getResponse();
            });
            var marcada = marcar.get();
            assertThat(java.util.List.of(marcada.getStatus(), bloquear.get().getStatus())).containsExactlyInAnyOrder(201,409);
            if (marcada.getStatus() == 201) {
                chamar(pro, patch(rota + "/" + json.readTree(marcada.getContentAsByteArray()).get("id").asLong() + "/cancelar?versao=0"))
                    .andExpect(status().isNoContent());
            }
        }
        db.update("UPDATE agendamento SET inicio=now()+interval '30 minutes', fim=now()+interval '75 minutes' WHERE id=?", nova);
        chamar(primeiro, patch(rota + "/" + nova + "/cancelar?versao=1")).andExpect(status().isConflict());
        chamar(pro, post(rota).content(pedido)).andExpect(status().isForbidden());
        var smtp = new org.springframework.mail.javamail.JavaMailSenderImpl();
        smtp.setHost(mailpit.getHost());
        smtp.setPort(mailpit.getMappedPort(1025));
        var lembretes = new br.com.agendafacil.notificacao.Lembretes(db, smtp, transacao, "agenda@example.test");
        db.update("UPDATE agendamento SET inicio=now()+interval '20 minutes', fim=now()+interval '65 minutes' WHERE id=?", reserva);
        lembretes.enviar();
        assertThat(db.queryForObject("SELECT lembrete_enviado FROM agendamento WHERE id=?", Boolean.class, nova)).isFalse();
        db.update("UPDATE usuario SET email_verificado=true WHERE id=(SELECT cliente_id FROM agendamento WHERE id=?)", nova);
        db.update("UPDATE agendamento SET lembrete_tentativa=? WHERE id=?", java.util.UUID.randomUUID(), nova);
        assertThat(lembretes.enviar().pendentesDeConferencia()).isEqualTo(1);
        db.update("UPDATE agendamento SET lembrete_tentativa=NULL WHERE id=?", nova);
        assertThat(lembretes.enviar().enviados()).isOne();
        assertThat(lembretes.enviar().enviados()).isZero();
        try (var http = java.net.http.HttpClient.newHttpClient()) {
            var uri = java.net.URI.create("http://" + mailpit.getHost() + ":" + mailpit.getMappedPort(8025) + "/api/v1/messages");
            var resposta = http.send(java.net.http.HttpRequest.newBuilder(uri).GET().build(),
                java.net.http.HttpResponse.BodyHandlers.ofString());
            assertThat(json.readTree(resposta.body()).get("total").asInt()).isEqualTo(1);
        }
        assertThat(db.queryForObject("SELECT lembrete_enviado FROM agendamento WHERE id=?", Boolean.class, nova)).isTrue();
        assertThat(db.queryForObject("SELECT lembrete_enviado FROM agendamento WHERE id=?", Boolean.class, reserva)).isFalse();
        String concluir = rota + "/" + nova + "/concluir";
        chamar(primeiro, patch(concluir)).andExpect(status().isForbidden());
        chamar(pro, patch(concluir)).andExpect(status().isConflict());
        db.update("UPDATE agendamento SET inicio=now()-interval '2 hours', fim=now()-interval '1 hour' WHERE id=?", nova);
        chamar(pro, patch(concluir)).andExpect(status().isNoContent());
        chamar(pro, patch(concluir)).andExpect(status().isNoContent());
        String avaliacao = rota + "/" + nova + "/avaliacao";
        byte[] cinco = json.writeValueAsBytes(Map.of("nota",5));
        chamar(segundo, put(avaliacao).content(cinco)).andExpect(status().isNotFound());
        chamar(primeiro, put(avaliacao).content(cinco)).andExpect(status().isNoContent());
        chamar(primeiro, put(avaliacao).content(json.writeValueAsBytes(Map.of("nota",4)))).andExpect(status().isNoContent());
        String apresentacao = BASE + "/" + id + "/apresentacao";
        chamar(primeiro, get(apresentacao)).andExpect(jsonPath("$.media").value(4.0))
            .andExpect(jsonPath("$.quantidade").value(1));
        var imagem = new java.awt.image.BufferedImage(8,8,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var bytesFoto = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(imagem,"jpeg",bytesFoto);
        var foto = json.writeValueAsBytes(Map.of("jpeg",java.util.Base64.getEncoder().encodeToString(bytesFoto.toByteArray())));
        chamar(primeiro, put(ME + "/foto").content(foto)).andExpect(status().isForbidden());
        chamar(pro, put(ME + "/foto").content(foto)).andExpect(status().isNoContent());
        chamar(primeiro, get(apresentacao)).andExpect(jsonPath("$.foto").isNotEmpty());
        chamar(pro, delete(ME + "/foto")).andExpect(status().isNoContent());
        String pagamento = rota + "/" + nova + "/recebimento?recebido=true&versao=";
        long versao = db.queryForObject("select versao from agendamento where id=?", Long.class, nova);
        chamar(primeiro, patch(pagamento + versao)).andExpect(status().isForbidden());
        chamar(pro, patch(pagamento + versao)).andExpect(status().isNoContent());
        chamar(pro, patch(pagamento + versao)).andExpect(status().isConflict());
        var periodo = db.queryForObject("select to_char(inicio at time zone 'America/Sao_Paulo','YYYY-MM') from agendamento where id=?", String.class, nova);
        chamar(pro, get(ME + "/indicadores?mes=" + periodo)).andExpect(jsonPath("$.recebido").value(99.9));
        chamar(pro, patch(pagamento.replace("true","false") + (versao+1))).andExpect(status().isNoContent());
        chamar(pro, get(ME + "/indicadores?mes=" + periodo)).andExpect(jsonPath("$.recebido").value(0));
        chamar(pro, get(rota + "/avisos?reserva=" + nova))
            .andExpect(jsonPath("$.content[0].tipo").value("Recebimento desfeito"))
            .andExpect(jsonPath("$.content[1].tipo").value("Recebimento registrado"));
        chamar(primeiro, get(rota + "/avisos?reserva=" + nova))
            .andExpect(jsonPath("$.content[0].tipo").value("Atendimento concluído"));
        chamar(pro, get(rota + "/meus?situacao=CONCLUIDO&nome=inexistente"))
            .andExpect(jsonPath("$.totalElements").value(0));
        var agora = java.time.Instant.now();
        var agenda = corpo(chamar(pro, get(ME + "/agenda").param("inicio", agora.minusSeconds(14400).toString())
            .param("fim", agora.plusSeconds(14400).toString())).andExpect(status().isOk()));
        assertThat(agenda.size()).isOne();
        assertThat(agenda.get(0).get("status").asText()).isEqualTo("CONCLUIDO");
        chamar(pro, delete(ME)).andExpect(status().isNoContent());
        chamar(primeiro, get(BASE + "/" + id)).andExpect(status().isNotFound());
        chamar(pro, get(ME)).andExpect(jsonPath("$.ativo").value(false));
        chamar(primeiro, get(rota + "/meus")).andExpect(status().isOk());
    }

    @Test
    void consultaHorariosPorServicoNoFusoDoProfissional() throws Exception {
        String pro = conta("PROFISSIONAL");
        long id = publicar(pro);
        long servico = corpo(chamar(pro, post(ME + "/servicos").content(SERVICO))).get("id").asLong();
        var domingo = java.time.LocalDate.now().plusWeeks(2)
            .with(java.time.temporal.TemporalAdjusters.next(java.time.DayOfWeek.SUNDAY));
        chamar(pro, put(ME + "/disponibilidades").content("""
            {"faixas":[{"diaSemana":7,"horaInicio":"09:00","horaFim":"11:00"}]}
            """)).andExpect(status().isOk());
        var inicio = domingo.atTime(9, 0).atZone(java.time.ZoneId.of("America/Sao_Paulo")).toInstant();
        chamar(pro, post(ME + "/bloqueios").content(json.writeValueAsBytes(Map.of(
            "inicio", inicio, "fim", inicio.plusSeconds(900), "motivo", "Intervalo")))).andExpect(status().isCreated());
        String url = BASE + "/" + id + "/horarios-disponiveis?data=" + domingo + "&servicoId=" + servico;
        chamar(conta("CLIENTE"), get(url + "&size=1")).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(2))
            .andExpect(jsonPath("$.content[0].inicio").value(inicio.plusSeconds(900).toString()));
        String cliente = conta("CLIENTE");
        long clienteId = corpo(chamar(cliente, get("/api/auth/me"))).get("id").asLong();
        long reserva = db.queryForObject("""
            INSERT INTO agendamento (profissional_id, cliente_id, servico_id, inicio, fim, status)
            VALUES (?, ?, ?, ?, ?, 'CONFIRMADO') RETURNING id
            """, Long.class, id, clienteId, servico, java.sql.Timestamp.from(inicio.plusSeconds(900)),
            java.sql.Timestamp.from(inicio.plusSeconds(3600)));
        chamar(cliente, get(url)).andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.content[0].inicio").value(inicio.plusSeconds(3600).toString()));
        db.update("UPDATE agendamento SET status = 'CANCELADO' WHERE id = ?", reserva);
        chamar(cliente, get(url)).andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void publicaEditaEExcluiPerfilEServicosSemExcluirConta() throws Exception {
        String pro = conta("PROFISSIONAL");
        String cliente = conta("CLIENTE");
        chamar(pro, get(ME)).andExpect(status().isNoContent());
        long id = publicar(pro);
        assertThat(publicar(pro)).isEqualTo(id);
        chamar(pro, put(ME).content("{\"especialidade\":\"Pilates\"}")).andExpect(status().isOk());
        chamar(cliente, get(BASE + "/" + id)).andExpect(jsonPath("$.especialidade").value("Pilates"))
            .andExpect(jsonPath("$.email").doesNotExist());
        String path = ME + "/servicos";
        long oferta = corpo(chamar(pro, post(path).content(SERVICO)).andExpect(status().isCreated())).get("id").asLong();
        chamar(pro, put(path + "/" + oferta).content(SERVICO.replace("Consulta","Retorno")))
            .andExpect(jsonPath("$.nome").value("Retorno"));
        chamar(cliente, get(BASE + "/" + id + "/servicos?size=1"))
            .andExpect(jsonPath("$.content[0].duracaoMinutos").value(45))
            .andExpect(jsonPath("$.totalElements").value(1));
        chamar(pro, delete(path + "/" + oferta)).andExpect(status().isNoContent());
        chamar(pro, post(path).content(SERVICO)).andExpect(status().isCreated());
        chamar(pro, delete(ME)).andExpect(status().isNoContent());
        chamar(cliente, get(BASE + "/" + id)).andExpect(status().isNotFound());
        chamar(pro, get("/api/auth/me")).andExpect(status().isOk());
    }

    @Test
    void substituiSemanaAtomicamenteEAceitaIntervalosContiguos() throws Exception {
        String pro = conta("PROFISSIONAL");
        publicar(pro);
        String path = ME + "/disponibilidades";
        String semana = """
            {"faixas":[{"diaSemana":7,"horaInicio":"09:00","horaFim":"11:00"},
                       {"diaSemana":7,"horaInicio":"11:00","horaFim":"00:00"}]}
            """;
        chamar(pro, put(path).content(semana)).andExpect(status().isOk());
        chamar(pro, put(path).content(semana.replace("\"horaInicio\":\"11:00\"", "\"horaInicio\":\"10:00\"")))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("INTERVALO_INVALIDO"));
        chamar(pro, put(path).content("{\"faixas\":[null]}")).andExpect(status().isBadRequest());
        chamar(pro, get(path)).andExpect(jsonPath("$.faixas[1].horaFim").value("00:00:00"));
        chamar(pro, get(path)).andExpect(jsonPath("$.faixas[1].horaInicio").value("11:00:00"));
        chamar(pro, put(path).content("{\"faixas\":[]}")).andExpect(status().isOk());
        chamar(pro, get(path)).andExpect(jsonPath("$.faixas").isEmpty());
    }

    @Test
    void protegeGestaoEIsolaRecursosEntreTitulares() throws Exception {
        mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        String cliente = conta("CLIENTE");
        chamar(cliente, get(ME)).andExpect(status().isForbidden());
        chamar(cliente, post(ME + "/servicos").content(SERVICO)).andExpect(status().isForbidden());
        String dono = conta("PROFISSIONAL");
        String outro = conta("PROFISSIONAL");
        publicar(dono);
        publicar(outro);
        String servicos = ME + "/servicos";
        String bloqueios = ME + "/bloqueios";
        long s = corpo(chamar(dono, post(servicos).content(SERVICO))).get("id").asLong();
        chamar(outro, put(servicos + "/" + s).content(SERVICO)).andExpect(status().isNotFound());
        chamar(outro, delete(servicos + "/" + s)).andExpect(status().isNotFound());
        long b = corpo(chamar(dono, post(bloqueios).content(BLOQUEIO)).andExpect(status().isCreated())).get("id").asLong();
        chamar(outro, delete(bloqueios + "/" + b)).andExpect(status().isNotFound());
        chamar(outro, get(bloqueios)).andExpect(jsonPath("$.content").isEmpty());
        chamar(dono, put(bloqueios + "/" + b).content(BLOQUEIO.replace("Almoço","Feriado")))
            .andExpect(jsonPath("$.motivo").value("Feriado"));
        chamar(dono, post(bloqueios).content(BLOQUEIO.replace("13:00:00","11:00:00"))).andExpect(status().isBadRequest());
        chamar(dono, delete(bloqueios + "/" + b)).andExpect(status().isNoContent());
    }
}
