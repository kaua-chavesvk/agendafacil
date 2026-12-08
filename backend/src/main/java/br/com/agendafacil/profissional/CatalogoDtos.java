package br.com.agendafacil.profissional;

import br.com.agendafacil.disponibilidade.Bloqueio;
import br.com.agendafacil.disponibilidade.Disponibilidade;
import br.com.agendafacil.servico.Servico;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;

public final class CatalogoDtos {
    private CatalogoDtos() {}

    public record DadosPerfil(@NotBlank @Size(max = 120) String especialidade, @Size(max = 1500) String bio, @Size(max = 100) String fuso) {}

    public record PerfilPublicado(Long id, String nome, String especialidade, String bio, String fuso, boolean ativo) {
        static PerfilPublicado de(Profissional p) {
            return new PerfilPublicado(p.getId(), p.getNome(), p.getEspecialidade(), p.getBio(), p.getFuso(), p.isAtivo());
        }
    }

    public record DadosServico(@NotBlank @Size(max = 120) String nome,
        @NotNull @Min(1) @Max(1440) Integer duracaoMinutos,
        @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal preco) {}

    public record Oferta(Long id, String nome, Integer duracaoMinutos, BigDecimal preco, boolean ativo) {
        static Oferta de(Servico s) {
            return new Oferta(s.getId(), s.getNome(), s.getDuracaoMinutos(), s.getPreco(), s.isAtivo());
        }
    }

    public record Faixa(@NotNull @Min(1) @Max(7) Integer diaSemana,
        @NotNull LocalTime horaInicio, @NotNull LocalTime horaFim) {
        static Faixa de(Disponibilidade d) {
            return new Faixa(d.getDiaSemana(), d.getHoraInicio(), d.getHoraFim());
        }
    }

    public record Semana(@NotNull @Size(max = 100) List<@NotNull @Valid Faixa> faixas) {}

    public record DadosBloqueio(@NotNull Instant inicio, @NotNull Instant fim,
        @NotBlank @Size(max = 200) String motivo) {}

    public record Pausa(Long id, Instant inicio, Instant fim, String motivo) {
        static Pausa de(Bloqueio b) {
            return new Pausa(b.getId(), b.getInicio(), b.getFim(), b.getMotivo());
        }
    }
}
