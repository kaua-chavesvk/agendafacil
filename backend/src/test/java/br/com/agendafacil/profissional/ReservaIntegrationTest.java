package br.com.agendafacil.profissional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import br.com.agendafacil.notificacao.Lembretes;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;

class ReservaIntegrationTest extends IntegracaoApi {
    private static final String RESERVAS = "/api/agendamentos";
    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    @Container
    static final GenericContainer<?> mailpit =
        new GenericContainer<>("axllent/mailpit:v1.27.4").withExposedPorts(1025, 8025);

    private String profissional;
    private String cliente;
    private long profissionalId;
    private long servicoId;
    private Instant inicio;

    @BeforeEach
    void abrirAgenda() throws Exception {
        profissional = conta("PROFISSIONAL");
        cliente = conta("CLIENTE");
        profissionalId = publicar(profissional);
        servicoId = corpo(chamar(profissional, post(ME + "/servicos").content(SERVICO))
            .andExpect(status().isCreated())).get("id").asLong();
        var dia = LocalDate.now(FUSO).plusWeeks(2);
        var faixa = Map.of("diaSemana", dia.getDayOfWeek().getValue(), "horaInicio", "09:00", "horaFim", "10:00");
        chamar(profissional, put(ME + "/disponibilidades").content(json.writeValueAsBytes(Map.of("faixas", List.of(faixa)))))
            .andExpect(status().isOk());
        inicio = dia.atTime(9, 0).atZone(FUSO).toInstant();
    }

    private byte[] pedido(Instant horario) throws Exception {
        return json.writeValueAsBytes(Map.of("profissionalId", profissionalId, "servicoId", servicoId, "inicio", horario));
    }

    private long reservar(String titular, Instant horario) throws Exception {
        return corpo(chamar(titular, post(RESERVAS).content(pedido(horario)))
            .andExpect(status().isCreated())).get("id").asLong();
    }

    private void moverParaPassado(long reservaId) {
        db.update("UPDATE agendamento SET inicio=now()-interval '2 hours', fim=now()-interval '1 hour' WHERE id=?", reservaId);
    }

    private long reservarEConcluir() throws Exception {
        long reservaId = reservar(cliente, inicio);
        moverParaPassado(reservaId);
        chamar(profissional, patch(RESERVAS + "/" + reservaId + "/concluir")).andExpect(status().isNoContent());
        return reservaId;
    }

    @Test
    void duasThreadsDisputamOMesmoHorarioComUm201EUm409() throws Exception {
        String outroCliente = conta("CLIENTE");
        byte[] dados = pedido(inicio);
        var barreira = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var respostas = new ArrayList<Future<Integer>>();
            for (String titular : List.of(cliente, outroCliente)) {
                respostas.add(executor.submit(() -> {
                    barreira.await(10, TimeUnit.SECONDS);
                    return chamar(titular, post(RESERVAS).content(dados)).andReturn().getResponse().getStatus();
                }));
            }
            assertThat(List.of(respostas.get(0).get(), respostas.get(1).get())).containsExactlyInAnyOrder(201, 409);
        }
        var lista = corpo(chamar(profissional, get(RESERVAS + "/meus")).andExpect(status().isOk()));
        assertThat(lista.get("totalElements").asLong()).isOne();
        assertThat(db.queryForObject("SELECT count(*) FROM agendamento WHERE profissional_id=?", Long.class, profissionalId)).isOne();
    }

    @Test
    void bloqueioPermiteAdjacenciaERejeitaSobreposicaoComReserva() throws Exception {
        reservar(cliente, inicio);
        byte[] parcial = json.writeValueAsBytes(Map.of("inicio", inicio.plusSeconds(1800), "fim", inicio.plusSeconds(3600), "motivo", "Pausa"));
        byte[] adjacente = json.writeValueAsBytes(Map.of("inicio", inicio.plusSeconds(2700), "fim", inicio.plusSeconds(3600), "motivo", "Pausa"));
        chamar(profissional, post(ME + "/bloqueios").content(parcial)).andExpect(status().isConflict());
        long pausa = corpo(chamar(profissional, post(ME + "/bloqueios").content(adjacente)).andExpect(status().isCreated())).get("id").asLong();
        chamar(profissional, put(ME + "/bloqueios/" + pausa).content(parcial)).andExpect(status().isConflict());
    }

    @Test
    void reservaPreservaNomeDoServicoEImpedeExcluirServicoOuPerfil() throws Exception {
        reservar(cliente, inicio);
        chamar(profissional, put(ME + "/servicos/" + servicoId).content(SERVICO.replace("Consulta", "Retorno"))).andExpect(status().isOk());
        chamar(profissional, get(RESERVAS + "/meus?grupo=PROXIMAS")).andExpect(jsonPath("$.content[0].servico").value("Consulta"));
        chamar(profissional, delete(ME + "/servicos/" + servicoId)).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("SERVICO_COM_RESERVAS"));
        chamar(profissional, delete(ME)).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PERFIL_COM_RESERVAS"));
    }

    @Test
    void servicoDesativadoSomeDoCatalogoPublico() throws Exception {
        chamar(profissional, patch(ME + "/servicos/" + servicoId + "/ativo?ativo=false")).andExpect(status().isNoContent());
        chamar(cliente, get(BASE + "/" + profissionalId + "/servicos")).andExpect(jsonPath("$.content").isEmpty());
        chamar(profissional, patch(ME + "/servicos/" + servicoId + "/ativo?ativo=true")).andExpect(status().isNoContent());
        chamar(cliente, get(BASE + "/" + profissionalId + "/servicos")).andExpect(jsonPath("$.content[0].id").value(servicoId));
    }

    @Test
    void cancelarDuasVezesLiberaAVagaEMantemOHistorico() throws Exception {
        long reserva = reservar(cliente, inicio);
        String cancelar = RESERVAS + "/" + reserva + "/cancelar?versao=0";
        chamar(conta("CLIENTE"), patch(cancelar)).andExpect(status().isNotFound());
        chamar(profissional, patch(cancelar)).andExpect(status().isNoContent());
        chamar(profissional, patch(cancelar)).andExpect(status().isNoContent());
        reservar(cliente, inicio);
        chamar(profissional, get(RESERVAS + "/meus?grupo=HISTORICO")).andExpect(jsonPath("$.content[0].id").value(reserva));
    }

    @Test
    void reagendarExigeQueOClienteSejaTitular() throws Exception {
        long reservaId = reservar(cliente, inicio);
        String outroCliente = conta("CLIENTE");
        var destino = inicio.plus(Duration.ofDays(14));
        var pedidoTroca = json.writeValueAsBytes(Map.of("inicio", destino, "versao", 0));
        String troca = RESERVAS + "/" + reservaId + "/reagendar";
        chamar(outroCliente, patch(troca).content(pedidoTroca)).andExpect(status().isNotFound());
        chamar(profissional, patch(troca).content(pedidoTroca)).andExpect(status().isForbidden());
    }

    @Test
    void reagendarRejeitaHorarioForaDaGradeEPreservaOrigem() throws Exception {
        long reservaId = reservar(cliente, inicio);
        var destino = inicio.plus(Duration.ofDays(14));
        String troca = RESERVAS + "/" + reservaId + "/reagendar";
        chamar(cliente, patch(troca).content(json.writeValueAsBytes(Map.of("inicio", destino.plusSeconds(60), "versao", 0))))
            .andExpect(status().isConflict());
        chamar(cliente, get(RESERVAS + "/meus?grupo=PROXIMAS")).andExpect(jsonPath("$.content[0].inicio").value(inicio.toString()));
    }

    @Test
    void reagendarNaoPermiteVagaOcupada() throws Exception {
        long reservaId = reservar(cliente, inicio);
        String outroCliente = conta("CLIENTE");
        var destino = inicio.plus(Duration.ofDays(7));
        long ocupadaId = reservar(outroCliente, destino);
        var troca = json.writeValueAsBytes(Map.of("inicio", destino, "versao", 0));

        chamar(cliente, patch(RESERVAS + "/" + reservaId + "/reagendar").content(troca))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("HORARIO_INDISPONIVEL"));
        chamar(cliente, get(RESERVAS + "/meus?grupo=PROXIMAS"))
            .andExpect(jsonPath("$.content[0].id").value(reservaId))
            .andExpect(jsonPath("$.content[0].inicio").value(inicio.toString()))
            .andExpect(jsonPath("$.content[0].versao").value(0));
        chamar(outroCliente, get(RESERVAS + "/meus?grupo=PROXIMAS"))
            .andExpect(jsonPath("$.content[0].id").value(ocupadaId))
            .andExpect(jsonPath("$.content[0].inicio").value(destino.toString()));
    }

    @Test
    void reagendarPreservaPrecoOriginalEInvalidaVersaoAnterior() throws Exception {
        long reservaId = reservar(cliente, inicio);
        var destino = inicio.plus(Duration.ofDays(14));
        var pedidoTroca = json.writeValueAsBytes(Map.of("inicio", destino, "versao", 0));
        String troca = RESERVAS + "/" + reservaId + "/reagendar";
        chamar(profissional, put(ME + "/servicos/" + servicoId).content(SERVICO.replace("99.90", "150.00"))).andExpect(status().isOk());
        chamar(cliente, patch(troca).content(pedidoTroca)).andExpect(status().isNoContent());
        chamar(profissional, patch(RESERVAS + "/" + reservaId + "/cancelar?versao=0")).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("RESERVA_ALTERADA"));
        chamar(cliente, patch(troca).content(pedidoTroca)).andExpect(status().isConflict());
        chamar(cliente, get(RESERVAS + "/meus?grupo=PROXIMAS")).andExpect(jsonPath("$.content[0].inicio").value(destino.toString()))
            .andExpect(jsonPath("$.content[0].preco").value(99.9));
    }

    @Test
    void buscaDoCatalogoFiltraPorEspecialidade() throws Exception {
        chamar(cliente, get(BASE + "?busca=fisio")).andExpect(jsonPath("$.totalElements").isNumber());
        chamar(cliente, get(BASE + "?busca=especialidadeinexistente")).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void indicadoresDoMesSomamReservasAbertasDoProfissional() throws Exception {
        reservar(cliente, inicio);
        var indicadores = ME + "/indicadores?mes=" + YearMonth.from(inicio.atZone(FUSO));
        chamar(cliente, get(indicadores)).andExpect(status().isForbidden());
        chamar(profissional, get(ME + "/indicadores?mes=2026-13")).andExpect(status().isBadRequest());
        chamar(profissional, get(indicadores)).andExpect(status().isOk())
            .andExpect(jsonPath("$.abertos").value(1)).andExpect(jsonPath("$.valorAberto").value(99.9))
            .andExpect(jsonPath("$.valorConcluido").value(0)).andExpect(jsonPath("$.semPreco").value(0));
    }

    @Test
    void bloquearEReservarSimultaneamentePermiteSomenteUmaOperacao() throws Exception {
        var barreira = new CyclicBarrier(2);
        byte[] dados = pedido(inicio);
        byte[] outroBloqueio = json.writeValueAsBytes(Map.of("inicio", inicio, "fim", inicio.plusSeconds(2700), "motivo", "Pausa"));
        try (var executor = Executors.newFixedThreadPool(2)) {
            var marcar = executor.submit(() -> {
                barreira.await(10, TimeUnit.SECONDS);
                return chamar(cliente, post(RESERVAS).content(dados)).andReturn().getResponse();
            });
            var bloquear = executor.submit(() -> {
                barreira.await(10, TimeUnit.SECONDS);
                return chamar(profissional, post(ME + "/bloqueios").content(outroBloqueio)).andReturn().getResponse();
            });
            var marcada = marcar.get();
            assertThat(List.of(marcada.getStatus(), bloquear.get().getStatus())).containsExactlyInAnyOrder(201, 409);
        }
    }

    @Test
    void clienteNaoPodeCancelarPertoDoInicio() throws Exception {
        long reservaId = reservar(cliente, inicio);
        db.update("UPDATE agendamento SET inicio=now()+interval '30 minutes', fim=now()+interval '75 minutes' WHERE id=?", reservaId);
        chamar(cliente, patch(RESERVAS + "/" + reservaId + "/cancelar?versao=0")).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("CANCELAMENTO_INDISPONIVEL"));
    }

    @Test
    void profissionalNaoPodeReservarComoCliente() throws Exception {
        chamar(profissional, post(RESERVAS).content(pedido(inicio))).andExpect(status().isForbidden());
    }

    @Test
    void lembreteExigeEmailVerificadoEEnviaUmaVezApenasParaReservaConfirmada() throws Exception {
        long cancelada = reservar(cliente, inicio);
        chamar(profissional, patch(RESERVAS + "/" + cancelada + "/cancelar?versao=0")).andExpect(status().isNoContent());
        long reservaId = reservar(cliente, inicio);
        db.update("UPDATE agendamento SET inicio=now()+interval '30 minutes', fim=now()+interval '75 minutes' WHERE id=?", reservaId);
        var smtp = new JavaMailSenderImpl();
        smtp.setHost(mailpit.getHost());
        smtp.setPort(mailpit.getMappedPort(1025));
        var lembretes = new Lembretes(db, smtp, "agenda@example.test");
        db.update("UPDATE agendamento SET inicio=now()+interval '20 minutes', fim=now()+interval '65 minutes' WHERE id=?", cancelada);
        lembretes.enviar();
        assertThat(db.queryForObject("SELECT lembrete_enviado FROM agendamento WHERE id=?", Boolean.class, reservaId)).isFalse();
        db.update("UPDATE usuario SET email_verificado=true WHERE id=(SELECT cliente_id FROM agendamento WHERE id=?)", reservaId);
        db.update("UPDATE agendamento SET lembrete_tentativa=? WHERE id=?", UUID.randomUUID(), reservaId);
        assertThat(lembretes.enviar().pendentesDeConferencia()).isEqualTo(1);
        db.update("UPDATE agendamento SET lembrete_tentativa=NULL WHERE id=?", reservaId);
        assertThat(lembretes.enviar().enviados()).isOne();
        assertThat(lembretes.enviar().enviados()).isZero();
        try (var http = HttpClient.newHttpClient()) {
            var uri = URI.create("http://" + mailpit.getHost() + ":" + mailpit.getMappedPort(8025) + "/api/v1/messages");
            var resposta = http.send(HttpRequest.newBuilder(uri).GET().build(),
                HttpResponse.BodyHandlers.ofString());
            assertThat(json.readTree(resposta.body()).get("total").asInt()).isEqualTo(1);
        }
        assertThat(db.queryForObject("SELECT lembrete_enviado FROM agendamento WHERE id=?", Boolean.class, reservaId)).isTrue();
        assertThat(db.queryForObject("SELECT lembrete_enviado FROM agendamento WHERE id=?", Boolean.class, cancelada)).isFalse();
    }

    @Test
    void concluirSoAposTerminoDoAtendimento() throws Exception {
        long reservaId = reservar(cliente, inicio);
        String concluir = RESERVAS + "/" + reservaId + "/concluir";
        chamar(cliente, patch(concluir)).andExpect(status().isForbidden());
        db.update("UPDATE agendamento SET inicio=now()-interval '10 minutes', fim=now()+interval '35 minutes' WHERE id=?", reservaId);
        chamar(profissional, patch(concluir)).andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("CONCLUSAO_INDISPONIVEL"));
        moverParaPassado(reservaId);
        chamar(profissional, patch(concluir)).andExpect(status().isNoContent());
        chamar(profissional, patch(concluir)).andExpect(status().isNoContent());
    }

    @Test
    void avaliacaoDoTitularAtualizaMediaSemDuplicarNota() throws Exception {
        long reservaId = reservarEConcluir();
        String outroCliente = conta("CLIENTE");
        String avaliacao = RESERVAS + "/" + reservaId + "/avaliacao";
        byte[] cinco = json.writeValueAsBytes(Map.of("nota", 5));
        chamar(outroCliente, put(avaliacao).content(cinco)).andExpect(status().isNotFound());
        chamar(cliente, put(avaliacao).content(cinco)).andExpect(status().isNoContent());
        chamar(cliente, put(avaliacao).content(json.writeValueAsBytes(Map.of("nota", 4)))).andExpect(status().isNoContent());
        String apresentacao = BASE + "/" + profissionalId + "/apresentacao";
        chamar(cliente, get(apresentacao)).andExpect(jsonPath("$.media").value(4.0))
            .andExpect(jsonPath("$.quantidade").value(1));
    }

    @Test
    void apenasProfissionalAtualizaFotoDoPerfil() throws Exception {
        String apresentacao = BASE + "/" + profissionalId + "/apresentacao";
        var imagem = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        var bytesFoto = new ByteArrayOutputStream();
        ImageIO.write(imagem, "jpeg", bytesFoto);
        var foto = json.writeValueAsBytes(Map.of("jpeg", Base64.getEncoder().encodeToString(bytesFoto.toByteArray())));
        chamar(cliente, put(ME + "/foto").content(foto)).andExpect(status().isForbidden());
        chamar(profissional, put(ME + "/foto").content(foto)).andExpect(status().isNoContent());
        chamar(cliente, get(apresentacao)).andExpect(jsonPath("$.foto").isNotEmpty());
        chamar(profissional, delete(ME + "/foto")).andExpect(status().isNoContent());
    }

    @Test
    void recebimentoExigeVersaoAtualEAtualizaIndicadoresEAvisos() throws Exception {
        long reservaId = reservarEConcluir();
        String pagamento = RESERVAS + "/" + reservaId + "/recebimento?recebido=true&versao=";
        long versao = db.queryForObject("select versao from agendamento where id=?", Long.class, reservaId);
        chamar(cliente, patch(pagamento + versao)).andExpect(status().isForbidden());
        chamar(profissional, patch(pagamento + versao)).andExpect(status().isNoContent());
        chamar(profissional, patch(pagamento + versao)).andExpect(status().isConflict());
        var periodo = db.queryForObject("select to_char(inicio at time zone 'America/Sao_Paulo','YYYY-MM') from agendamento where id=?", String.class, reservaId);
        chamar(profissional, get(ME + "/indicadores?mes=" + periodo)).andExpect(jsonPath("$.recebido").value(99.9));
        chamar(profissional, patch(pagamento.replace("true", "false") + (versao + 1))).andExpect(status().isNoContent());
        chamar(profissional, get(ME + "/indicadores?mes=" + periodo)).andExpect(jsonPath("$.recebido").value(0));
        chamar(profissional, get(RESERVAS + "/avisos?reserva=" + reservaId))
            .andExpect(jsonPath("$.content[0].tipo").value("Recebimento desfeito"))
            .andExpect(jsonPath("$.content[1].tipo").value("Recebimento registrado"));
        chamar(cliente, get(RESERVAS + "/avisos?reserva=" + reservaId))
            .andExpect(jsonPath("$.content[0].tipo").value("Atendimento concluído"));
    }

    @Test
    void agendaMostraReservaConcluidaEHistoricoSobreviveARetiradaDoPerfil() throws Exception {
        long reservaId = reservarEConcluir();
        chamar(profissional, get(RESERVAS + "/meus?situacao=CONCLUIDO&nome=inexistente"))
            .andExpect(jsonPath("$.totalElements").value(0));
        var agora = Instant.now();
        var agenda = corpo(chamar(profissional, get(ME + "/agenda").param("inicio", agora.minusSeconds(14400).toString())
            .param("fim", agora.plusSeconds(14400).toString())).andExpect(status().isOk()));
        assertThat(agenda.size()).isOne();
        assertThat(agenda.get(0).get("status").asText()).isEqualTo("CONCLUIDO");
        chamar(profissional, delete(ME)).andExpect(status().isNoContent());
        chamar(cliente, get(BASE + "/" + profissionalId)).andExpect(status().isNotFound());
        chamar(profissional, get(ME)).andExpect(jsonPath("$.ativo").value(false));
        chamar(cliente, get(RESERVAS + "/meus")).andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].id").value(reservaId));
    }
}
