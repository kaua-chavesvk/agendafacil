package br.com.agendafacil.agendamento;

import br.com.agendafacil.agendamento.ReservaDtos.Grupo;
import br.com.agendafacil.agendamento.ReservaDtos.Movimento;
import br.com.agendafacil.agendamento.ReservaDtos.Mudanca;
import br.com.agendafacil.agendamento.ReservaDtos.Pedido;
import br.com.agendafacil.agendamento.ReservaDtos.Reserva;
import br.com.agendafacil.agendamento.jdbc.ReservaJdbcRepository;
import br.com.agendafacil.shared.Pagina;
import br.com.agendafacil.shared.exception.ApiException;
import br.com.agendafacil.shared.exception.ErroApi;
import br.com.agendafacil.usuario.Perfil;
import br.com.agendafacil.usuario.Usuario;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReservaService {
    private final ConsultaHorarios horarios;
    private final ReservaJdbcRepository reservas;
    private final Duration prazo;

    public ReservaService(ConsultaHorarios horarios, ReservaJdbcRepository reservas,
            @Value("${app.cancelamento-antecedencia}") Duration prazo) {
        if (prazo.isNegative()) throw new IllegalArgumentException("Antecedência negativa");
        this.horarios = horarios;
        this.reservas = reservas;
        this.prazo = prazo;
    }

    @Transactional
    public Map<String, Long> reservar(Usuario usuario, Pedido pedido) {
        if (usuario.getPerfil() != Perfil.CLIENTE)
            throw erro(HttpStatus.FORBIDDEN, "PERFIL_INVALIDO", "Apenas clientes podem reservar.");
        var fuso = reservas.bloquearProfissional(pedido.profissionalId()).orElseThrow(ReservaService::ausente);
        var data = pedido.inicio().atZone(fuso).toLocalDate();
        var slot = horarios.listar(pedido.profissionalId(), pedido.servicoId(), data).stream()
            .filter(h -> h.inicio().equals(pedido.inicio())).findFirst().orElseThrow(ReservaService::ocupado);
        long id = reservas.inserir(usuario.getId(), pedido.profissionalId(), pedido.servicoId(), slot.inicio(), slot.fim())
            .orElseThrow(ReservaService::ocupado);
        return Map.of("id", id);
    }

    @Transactional(readOnly = true)
    public Pagina<Reserva> meus(Usuario usuario, Pageable pagina, Grupo grupo, LocalDate data, String nome, String situacao) {
        return Pagina.de(reservas.listar(usuario.getId(), usuario.getPerfil(), pagina, grupo, data, nome, situacao, prazo));
    }

    public Pagina<Movimento> avisos(Usuario usuario, Pageable pagina, Long reserva) {
        return Pagina.de(reservas.listarMovimentos(usuario.getId(), usuario.getPerfil(), pagina, reserva));
    }

    @Transactional
    public void reagendar(Usuario usuario, long id,
                          Mudanca pedido) {
        if (usuario.getPerfil() != Perfil.CLIENTE)
            throw erro(HttpStatus.FORBIDDEN, "PERFIL_INVALIDO", "Apenas o cliente pode reagendar.");
        var atual = reservas.bloquearParaReagendar(id, usuario.getId()).orElseThrow(ReservaService::ausente);
        if (atual.versao() != pedido.versao() || atual.status() != StatusReserva.CONFIRMADO)
            throw erro(HttpStatus.CONFLICT, "RESERVA_ALTERADA", "A reserva mudou. Atualize a lista.");
        if (Instant.now().isAfter(atual.inicio().minus(prazo)))
            throw erro(HttpStatus.CONFLICT, "PRAZO_ENCERRADO", "O prazo de reagendamento terminou.");
        var data = pedido.inicio().atZone(atual.fuso()).toLocalDate();
        var slot = horarios.listar(atual.profissional(), atual.servico(), data).stream()
            .filter(h -> h.inicio().equals(pedido.inicio())).findFirst().orElseThrow(ReservaService::ocupado);
        if (!Duration.between(slot.inicio(), slot.fim()).equals(Duration.between(atual.inicio(), atual.fim())))
            throw erro(HttpStatus.CONFLICT, "DURACAO_ALTERADA", "A duração do serviço mudou. Consulte o profissional.");
        if (!reservas.reagendar(id, slot.inicio(), slot.fim(), atual.fuso())) throw ocupado();
    }

    @Transactional
    public void cancelar(Usuario usuario, long id, Long versao) {
        if (versao == null) throw erro(HttpStatus.CONFLICT, "RESERVA_ALTERADA", "Atualize a página e confira o horário antes de cancelar.");
        var reserva = reservas.bloquearParaCancelar(id, usuario.getId()).orElseThrow(ReservaService::ausente);
        if (reserva.status() == StatusReserva.CANCELADO) return;
        if (reserva.versao() != versao)
            throw erro(HttpStatus.CONFLICT, "RESERVA_ALTERADA", "A reserva mudou. Atualize a página e confira o horário.");
        if (reserva.status() == StatusReserva.CONCLUIDO || Instant.now().isAfter(reserva.inicio().minus(prazo)))
            throw erro(HttpStatus.CONFLICT, "CANCELAMENTO_INDISPONIVEL", "O prazo de cancelamento terminou.");
        reservas.cancelar(id);
    }

    public void receber(Usuario usuario, long id,
                        boolean recebido, long versao) {
        if (usuario.getPerfil() != Perfil.PROFISSIONAL)
            throw erro(HttpStatus.FORBIDDEN, "PERFIL_INVALIDO", "Apenas profissionais podem registrar recebimentos.");
        if (!reservas.registrarRecebimento(id, usuario.getId(), recebido, versao))
            throw erro(HttpStatus.CONFLICT, "RECEBIMENTO_INVALIDO",
                "Confira se o atendimento foi concluído e atualize a lista antes de tentar novamente.");
    }

    @Transactional
    public void concluir(Usuario usuario, long id) {
        if (usuario.getPerfil() != Perfil.PROFISSIONAL)
            throw erro(HttpStatus.FORBIDDEN, "PERFIL_INVALIDO", "Somente o profissional pode concluir o atendimento.");
        var estado = reservas.bloquearParaConcluir(id, usuario.getId()).orElseThrow(ReservaService::ausente);
        if (estado.status() == StatusReserva.CONCLUIDO) return;
        if (estado.status() != StatusReserva.CONFIRMADO || estado.fim().isAfter(Instant.now()))
            throw erro(HttpStatus.CONFLICT, "CONCLUSAO_INDISPONIVEL", "Só é possível concluir uma reserva confirmada após o término.");
        reservas.concluir(id);
    }

    private static ApiException ocupado() {
        return erro(HttpStatus.CONFLICT, "HORARIO_INDISPONIVEL", "Este horário já não está disponível. Escolha outro.");
    }

    private static ApiException ausente() {
        return erro(HttpStatus.NOT_FOUND, "NAO_ENCONTRADO", "Registro não encontrado.");
    }

    private static ApiException erro(HttpStatus status, String codigo, String mensagem) {
        return new ApiException(status, new ErroApi(codigo, mensagem));
    }
}
