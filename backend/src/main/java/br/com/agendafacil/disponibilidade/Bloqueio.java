package br.com.agendafacil.disponibilidade;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;

@Entity
public class Bloqueio {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long profissionalId;
    private Instant inicio;
    private Instant fim;
    private String motivo;

    protected Bloqueio() {}

    public Bloqueio(Long profissionalId) {
        this.profissionalId = profissionalId;
    }

    public void editar(Instant inicio, Instant fim, String motivo) {
        this.inicio = inicio;
        this.fim = fim;
        this.motivo = motivo.strip();
    }

    public Long getId() { return id; }
    public Instant getInicio() { return inicio; }
    public Instant getFim() { return fim; }
    public String getMotivo() { return motivo; }
}
