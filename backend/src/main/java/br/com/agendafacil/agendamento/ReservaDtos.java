package br.com.agendafacil.agendamento;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.time.Instant;

public final class ReservaDtos {
    private ReservaDtos() {}

    public enum Grupo { TODAS, PROXIMAS, HISTORICO }

    public record Pedido(@NotNull @Positive Long profissionalId, @NotNull @Positive Long servicoId,
                         @NotNull Instant inicio) {}

    public record Mudanca(@NotNull Instant inicio, @NotNull @PositiveOrZero Long versao) {}

    public record Reserva(long id, String servico, String profissional, String cliente, String fuso,
                          Instant inicio, Instant fim, StatusReserva status, Instant cancelarAte, boolean dentroDoPrazo,
                          long profissionalId, long servicoId, BigDecimal preco, long versao,
                          String fusoAgenda, boolean podeReagendar, boolean recebido, Integer nota) {}

    public record Movimento(long id, String tipo, String servico, Instant momento, Instant inicio,
                            String fuso, BigDecimal valor) {}
}
