package br.com.agendafacil.auth;

import br.com.agendafacil.usuario.Perfil;
import br.com.agendafacil.usuario.Usuario;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class AuthDtos {
    private AuthDtos() {}

    public enum PerfilPublico {
        CLIENTE, PROFISSIONAL
    }

    public record Registro(
        @NotBlank(message = "Informe seu nome.")
        @Size(max = 120, message = "Use no máximo 120 caracteres.") String nome,
        @NotBlank(message = "Informe seu e-mail.")
        @Email(message = "Informe um e-mail válido.")
        @Size(max = 254, message = "Use no máximo 254 caracteres.") String email,
        @NotBlank(message = "Informe sua senha.")
        @Size(min = 8, max = 72, message = "Use de 8 a 72 caracteres.") String senha,
        @NotNull(message = "Escolha um perfil.") PerfilPublico perfil
    ) { public Registro { if (email != null) email = email.strip(); } }

    public record Login(
        @NotBlank(message = "Informe seu e-mail.")
        @Email(message = "Informe um e-mail válido.")
        @Size(max = 254, message = "Use no máximo 254 caracteres.") String email,
        @NotBlank(message = "Informe sua senha.")
        @Size(max = 72, message = "Use no máximo 72 caracteres.") String senha
    ) { public Login { if (email != null) email = email.strip(); } }

    public record Conta(Long id, String nome, String email, Perfil perfil, boolean emailVerificado, java.time.Instant sessaoExpiraEm) {
        static Conta de(Usuario usuario, java.time.Instant expira) {
            return new Conta(usuario.getId(), usuario.getNome(), usuario.getEmail(), usuario.getPerfil(), usuario.isEmailVerificado(), expira);
        }
    }

    public record Sessao(String token, String tipo, long expiraEmSegundos) {}
}
