package br.com.agendafacil.profissional;

import static br.com.agendafacil.profissional.CatalogoDtos.*;

import br.com.agendafacil.disponibilidade.*;
import br.com.agendafacil.servico.*;
import br.com.agendafacil.usuario.Usuario;
import br.com.agendafacil.shared.exception.*;
import static br.com.agendafacil.profissional.CatalogoService.*;
import jakarta.persistence.LockModeType;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class OfertasService {
    private final CatalogoService catalogo;
    private final ServicoRepository servicos;

    public OfertasService(CatalogoService catalogo, ServicoRepository servicos) {
        this.catalogo = catalogo;
        this.servicos = servicos;
    }

    public Page<Oferta> listarServicos(Long profissionalId, Pageable pagina) {
        if (!catalogo.existe(profissionalId)) throw ausente("Perfil");
        return servicos.findByProfissionalId(profissionalId, ordenarPorId(pagina)).map(Oferta::de);
    }

    @Transactional
    public Oferta salvarServico(Long usuarioId, Long id, DadosServico dados) {
        Long profissionalId = catalogo.perfilParaEdicao(usuarioId).getId();
        Servico servico = id == null ? new Servico(profissionalId)
            : servicos.findByIdAndProfissionalId(id, profissionalId).orElseThrow(() -> ausente("Serviço"));
        servico.editar(dados.nome(), dados.duracaoMinutos(), dados.preco());
        return Oferta.de(servicos.save(servico));
    }

    @Transactional
    public void excluirServico(Long usuarioId, Long id) {
        Long profissionalId = catalogo.perfilParaEdicao(usuarioId).getId();
        servicos.delete(servicos.findByIdAndProfissionalId(id, profissionalId).orElseThrow(() -> ausente("Serviço")));
    }

}
