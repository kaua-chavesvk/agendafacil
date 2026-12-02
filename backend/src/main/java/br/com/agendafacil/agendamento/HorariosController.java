package br.com.agendafacil.agendamento;

import br.com.agendafacil.disponibilidade.DisponibilidadeRepository;
import br.com.agendafacil.profissional.ProfissionalRepository;
import br.com.agendafacil.servico.ServicoRepository;
import br.com.agendafacil.shared.exception.*;
import java.sql.Timestamp;
import java.time.*;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/profissionais/{id}/horarios-disponiveis")
public class HorariosController {
    private final ConsultaHorarios consulta;

    public HorariosController(ConsultaHorarios consulta) { this.consulta = consulta; }

    @GetMapping
    @Transactional(readOnly = true)
    Page<HorariosLivres.Intervalo> listar(@PathVariable Long id, @RequestParam Long servicoId,
            @RequestParam LocalDate data, Pageable pagina) {
        var horarios = consulta.listar(id, servicoId, data);
        int primeiro = (int) Math.min(pagina.getOffset(), horarios.size());
        return new PageImpl<>(horarios.subList(primeiro, Math.min(primeiro + pagina.getPageSize(), horarios.size())),
            pagina, horarios.size());
    }

}
