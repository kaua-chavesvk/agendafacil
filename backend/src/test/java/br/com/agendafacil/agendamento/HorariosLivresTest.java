package br.com.agendafacil.agendamento;

import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static br.com.agendafacil.agendamento.HorariosLivres.*;

class HorariosLivresTest {
    private final ZoneId utc = ZoneOffset.UTC;
    private final LocalDate domingo = LocalDate.parse("2030-01-06");

    @Test
    void descontaPausasSobrepostasEPreservaSomenteDuracoesCompletas() {
        var turno = new Expediente(LocalTime.of(9, 0), LocalTime.of(12, 0));
        var pausas = List.of(new Intervalo(instant("09:50"), instant("10:10")),
            new Intervalo(instant("10:05"), instant("10:20")));
        var horarios = calcular(domingo, utc, 45, List.of(turno), pausas, instant("09:01"));
        assertThat(horarios).containsExactly(new Intervalo(instant("10:20"), instant("11:05")),
            new Intervalo(instant("11:05"), instant("11:50")));
    }

    @Test
    void descontaReservaEmCadaTurnoDoMesmoDia() {
        var turnos = List.of(new Expediente(LocalTime.of(8, 0), LocalTime.NOON),
            new Expediente(LocalTime.of(14, 0), LocalTime.of(18, 0)));
        var pausas = List.of(new Intervalo(instant("09:00"), instant("10:00")),
            new Intervalo(instant("15:00"), instant("16:00")));
        assertThat(calcular(domingo, utc, 60, turnos, pausas, Instant.EPOCH)).extracting(Intervalo::inicio)
            .containsExactly(instant("08:00"), instant("10:00"), instant("11:00"), instant("14:00"), instant("16:00"), instant("17:00"));
    }

    @Test
    void terminaAMeiaNoite() {
        var turno = new Expediente(LocalTime.of(23, 0), LocalTime.MIDNIGHT);
        assertThat(calcular(domingo, utc, 60, List.of(turno), List.of(), Instant.EPOCH))
            .containsExactly(new Intervalo(instant("23:00"), instant("23:00").plusSeconds(3600)));
    }

    @Test
    void respeitaHoraRepetidaEHoraInexistente() {
        var fuso = ZoneId.of("America/New_York");
        var turno = List.of(new Expediente(LocalTime.of(1, 0), LocalTime.of(4, 0)));
        assertThat(calcular(LocalDate.parse("2026-11-01"), fuso, 60, turno, List.of(), Instant.EPOCH)).hasSize(4);
        assertThat(calcular(LocalDate.parse("2026-03-08"), fuso, 60, turno, List.of(), Instant.EPOCH)).hasSize(2);
    }

    private Instant instant(String hora) {
        return domingo.atTime(LocalTime.parse(hora)).toInstant(ZoneOffset.UTC);
    }
}
