package br.com.agendafacil.profissional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class CatalogoIntegrationTest extends IntegracaoApi {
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
