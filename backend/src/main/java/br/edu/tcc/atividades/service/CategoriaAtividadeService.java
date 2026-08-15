package br.edu.tcc.atividades.service;

import java.util.List;

import org.springframework.stereotype.Service;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.dto.request.CategoriaRequest;
import br.edu.tcc.atividades.dto.response.CategoriaResponse;
import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.exception.RegraNegocioException;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CategoriaAtividadeService {

    private final CategoriaAtividadeRepository categoriaAtividadeRepository;

    public List<CategoriaResponse> listar() {
        return categoriaAtividadeRepository.findAll().stream()
            .map(this::mapToResponse)
            .toList();
    }

    public List<CategoriaResponse> listarAtivas() {
        return categoriaAtividadeRepository.findByAtivaTrue().stream()
            .map(this::mapToResponse)
            .toList();
    }

    public CategoriaResponse criar(CategoriaRequest request) {
        if (categoriaAtividadeRepository.existsByNome(request.nome())) {
            throw new RegraNegocioException("Já existe uma categoria com o nome '" + request.nome() + "'.");
        }

        CategoriaAtividade categoria = CategoriaAtividade.builder()
            .nome(request.nome())
            .tetoHoras(request.tetoHoras())
            .percentualAproveitamento(request.percentualAproveitamento())
            .ativa(true)
            .build();

        return mapToResponse(categoriaAtividadeRepository.save(categoria));
    }

    public CategoriaResponse atualizar(Long id, CategoriaRequest request) {
        CategoriaAtividade categoria = buscar(id);
        categoria.setNome(request.nome());
        categoria.setTetoHoras(request.tetoHoras());
        categoria.setPercentualAproveitamento(request.percentualAproveitamento());
        return mapToResponse(categoriaAtividadeRepository.save(categoria));
    }

    public CategoriaResponse alterarStatusAtiva(Long id, boolean ativa) {
        CategoriaAtividade categoria = buscar(id);
        categoria.setAtiva(ativa);
        return mapToResponse(categoriaAtividadeRepository.save(categoria));
    }

    private CategoriaAtividade buscar(Long id) {
        return categoriaAtividadeRepository.findById(id)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Categoria não encontrada: id=" + id));
    }

    private CategoriaResponse mapToResponse(CategoriaAtividade categoria) {
        return new CategoriaResponse(
            categoria.getId(),
            categoria.getNome(),
            categoria.getTetoHoras(),
            categoria.getPercentualAproveitamento(),
            categoria.isAtiva());
    }
}
