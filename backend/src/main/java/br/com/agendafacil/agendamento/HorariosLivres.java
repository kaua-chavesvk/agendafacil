package br.com.agendafacil.agendamento;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class HorariosLivres {
    record Intervalo(Instant inicio, Instant fim) {}
    record Expediente(LocalTime inicio, LocalTime fim) {
        boolean atende(LocalTime hora) {
            return !hora.isBefore(inicio) && (fim.equals(LocalTime.MIDNIGHT) || hora.isBefore(fim));
        }
    }

    static List<Intervalo> calcular(LocalDate data, ZoneId fuso, int minutos,
            List<Expediente> semana, List<Intervalo> ocupados, Instant agora) {
        if (minutos < 1) throw new IllegalArgumentException("Duração inválida");
        Instant inicio = data.atStartOfDay(fuso).toInstant();
        Instant fim = data.plusDays(1).atStartOfDay(fuso).toInstant();
        List<Intervalo> horarios = new ArrayList<>();
        // O custo por faixa é limitado aos minutos reais de um único dia mais os intervalos ocupados.
        // Percorrer instantes em ordem preserva as duas ocorrências de uma hora em transições de fuso.
        for (var faixa : semana) {
            int livres = 0;
            int pausa = 0;
            for (Instant cursor = inicio; cursor.isBefore(fim); cursor = cursor.plusSeconds(60)) {
                Instant proximo = cursor.plusSeconds(60);
                while (pausa < ocupados.size() && !ocupados.get(pausa).fim().isAfter(cursor)) pausa++;
                boolean ocupado = pausa < ocupados.size() && ocupados.get(pausa).inicio().isBefore(proximo);
                if (ocupado || !faixa.atende(cursor.atZone(fuso).toLocalTime())) {
                    livres = 0;
                } else if (++livres == minutos) {
                    var slot = new Intervalo(proximo.minusSeconds(minutos * 60L), proximo);
                    if (!slot.inicio().isBefore(agora)) horarios.add(slot);
                    livres = 0;
                }
            }
        }
        horarios.sort(Comparator.comparing(Intervalo::inicio));
        return horarios;
    }
}
