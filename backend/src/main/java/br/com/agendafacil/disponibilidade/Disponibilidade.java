package br.com.agendafacil.disponibilidade;

import java.time.LocalTime;
import jakarta.persistence.*;

@Entity
public class Disponibilidade {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long profissionalId;
    private Integer diaSemana;
    private LocalTime horaInicio;
    private LocalTime horaFim;

    protected Disponibilidade() {}

    public Disponibilidade(Long profissionalId) {
        this.profissionalId = profissionalId;
    }

    public void editar(Integer diaSemana, LocalTime horaInicio, LocalTime horaFim) {
        this.diaSemana = diaSemana;
        this.horaInicio = horaInicio;
        this.horaFim = horaFim;
    }

    public Long getId() { return id; }
    public Integer getDiaSemana() { return diaSemana; }
    public LocalTime getHoraInicio() { return horaInicio; }
    public LocalTime getHoraFim() { return horaFim; }
}
