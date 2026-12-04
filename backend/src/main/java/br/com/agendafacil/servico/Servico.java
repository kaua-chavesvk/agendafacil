package br.com.agendafacil.servico;

import java.math.BigDecimal;
import jakarta.persistence.*;

@Entity
public class Servico {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private boolean ativo = true;
    public boolean isAtivo() { return ativo; }
    public void setAtivo(boolean ativo) { this.ativo = ativo; }
    private Long profissionalId;
    private String nome;
    private Integer duracaoMinutos;
    private BigDecimal preco;

    protected Servico() {}

    public Servico(Long profissionalId) {
        this.profissionalId = profissionalId;
    }

    public void editar(String nome, Integer duracaoMinutos, BigDecimal preco) {
        this.nome = nome.strip();
        this.duracaoMinutos = duracaoMinutos;
        this.preco = preco;
    }

    public Long getId() { return id; }
    public String getNome() { return nome; }
    public Integer getDuracaoMinutos() { return duracaoMinutos; }
    public BigDecimal getPreco() { return preco; }
}
