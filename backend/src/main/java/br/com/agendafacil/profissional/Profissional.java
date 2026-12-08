package br.com.agendafacil.profissional;

import br.com.agendafacil.usuario.Usuario;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;

@Entity
public class Profissional {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private boolean ativo = true;
    public boolean isAtivo() { return ativo; }
    public void setAtivo(boolean ativo) { this.ativo = ativo; }
    @OneToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;
    private String especialidade;
    private String bio;
    private String fuso = "America/Sao_Paulo";

    public String getFuso() { return fuso; }
    void alterarFuso(String fuso) { this.fuso = fuso; }

    protected Profissional() {}

    Profissional(Usuario usuario) {
        this.usuario = usuario;
    }

    void editar(String especialidade, String bio) {
        this.especialidade = especialidade.strip();
        this.bio = bio == null ? "" : bio.strip();
    }

    public Long getId() { return id; }
    public String getNome() { return usuario.getNome(); }
    public String getEspecialidade() { return especialidade; }
    public String getBio() { return bio; }
}
