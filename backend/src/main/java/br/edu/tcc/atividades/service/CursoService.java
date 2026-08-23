package br.edu.tcc.atividades.service;

import java.util.List;

import org.springframework.stereotype.Service;

import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.dto.request.CursoRequest;
import br.edu.tcc.atividades.dto.response.CursoResponse;
import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.repository.CursoRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CursoService {

    private final CursoRepository cursoRepository;

    public List<CursoResponse> listar() {
        return cursoRepository.findAll().stream()
            .map(this::mapToResponse)
            .toList();
    }

    public CursoResponse criar(CursoRequest request) {
        Curso curso = Curso.builder()
            .nome(request.nome())
            .cargaHorariaComplementarExigida(request.cargaHorariaComplementarExigida())
            .build();
        return mapToResponse(cursoRepository.save(curso));
    }

    public CursoResponse atualizar(Long id, CursoRequest request) {
        Curso curso = cursoRepository.findById(id)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Curso não encontrado: id=" + id));
        curso.setNome(request.nome());
        curso.setCargaHorariaComplementarExigida(request.cargaHorariaComplementarExigida());
        return mapToResponse(cursoRepository.save(curso));
    }

    private CursoResponse mapToResponse(Curso curso) {
        return new CursoResponse(curso.getId(), curso.getNome(), curso.getCargaHorariaComplementarExigida());
    }
}
