package br.com.agendafacil.profissional;

import static br.com.agendafacil.profissional.CatalogoDtos.DadosServico;
import static br.com.agendafacil.profissional.CatalogoDtos.Oferta;
import static br.com.agendafacil.profissional.CatalogoService.ausente;
import static br.com.agendafacil.profissional.CatalogoService.ordenarPorId;
import br.com.agendafacil.servico.Servico;
import br.com.agendafacil.servico.ServicoRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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
        return servicos.findByProfissionalIdAndAtivoTrue(profissionalId, ordenarPorId(pagina)).map(Oferta::de);
    }

    public Page<Oferta> meusServicos(Long usuarioId, Pageable pagina) {
        return servicos.findByProfissionalId(catalogo.perfilDoUsuario(usuarioId).getId(), ordenarPorId(pagina)).map(Oferta::de);
    }

    @Transactional
    public void ativar(Long usuarioId, Long id, boolean ativo) {
        var profissional = catalogo.perfilParaEdicao(usuarioId);
        servicos.findByIdAndProfissionalId(id, profissional.getId()).orElseThrow(() -> ausente("Serviço")).setAtivo(ativo);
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
        var servico = servicos.findByIdAndProfissionalId(id, profissionalId).orElseThrow(() -> ausente("Serviço"));
        if (catalogo.temHistorico("servico_id", id)) throw new br.com.agendafacil.shared.exception.ApiException(
            org.springframework.http.HttpStatus.CONFLICT, new br.com.agendafacil.shared.exception.ErroApi(
                "SERVICO_COM_RESERVAS", "Este serviço tem reservas. Desative-o para preservar o histórico."));
        servicos.delete(servico);
    }

}
