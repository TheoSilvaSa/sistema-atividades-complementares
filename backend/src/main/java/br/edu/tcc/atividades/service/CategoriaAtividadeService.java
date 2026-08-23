package br.edu.tcc.atividades.service;

import java.util.List;

import org.springframework.stereotype.Service;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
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
        validarModoCalculo(request);

        CategoriaAtividade categoria = CategoriaAtividade.builder()
            .nome(request.nome())
            .tetoHoras(request.tetoHoras())
            .eixoAcademico(request.eixoAcademico())
            .modoCalculo(request.modoCalculo())
            .percentualAproveitamento(request.percentualAproveitamento())
            .horasFixasPorComprovante(request.horasFixasPorComprovante())
            .horasMinimasComprovante(request.horasMinimasComprovante())
            .horasMaximasComprovante(request.horasMaximasComprovante())
            .ativa(true)
            .build();

        return mapToResponse(categoriaAtividadeRepository.save(categoria));
    }

    public CategoriaResponse atualizar(Long id, CategoriaRequest request) {
        validarModoCalculo(request);

        CategoriaAtividade categoria = buscar(id);
        categoria.setNome(request.nome());
        categoria.setTetoHoras(request.tetoHoras());
        categoria.setEixoAcademico(request.eixoAcademico());
        categoria.setModoCalculo(request.modoCalculo());
        categoria.setPercentualAproveitamento(request.percentualAproveitamento());
        categoria.setHorasFixasPorComprovante(request.horasFixasPorComprovante());
        categoria.setHorasMinimasComprovante(request.horasMinimasComprovante());
        categoria.setHorasMaximasComprovante(request.horasMaximasComprovante());
        return mapToResponse(categoriaAtividadeRepository.save(categoria));
    }

    public CategoriaResponse alterarStatusAtiva(Long id, boolean ativa) {
        CategoriaAtividade categoria = buscar(id);
        categoria.setAtiva(ativa);
        return mapToResponse(categoriaAtividadeRepository.save(categoria));
    }

    private void validarModoCalculo(CategoriaRequest request) {
        if (request.modoCalculo() == ModoCalculoCategoria.PERCENTUAL) {
            if (request.percentualAproveitamento() == null) {
                throw new RegraNegocioException(
                    "Categorias com modo de cálculo percentual exigem o percentual de aproveitamento.");
            }
            if (request.horasFixasPorComprovante() != null) {
                throw new RegraNegocioException(
                    "Categorias com modo de cálculo percentual não devem informar horas fixas por comprovante.");
            }
        } else {
            if (request.horasFixasPorComprovante() == null) {
                throw new RegraNegocioException(
                    "Categorias com modo de cálculo por horas fixas exigem o valor de horas fixas por comprovante.");
            }
            if (request.percentualAproveitamento() != null) {
                throw new RegraNegocioException(
                    "Categorias com modo de cálculo por horas fixas não devem informar percentual de aproveitamento.");
            }
        }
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
            categoria.getEixoAcademico(),
            categoria.getModoCalculo(),
            categoria.getPercentualAproveitamento(),
            categoria.getHorasFixasPorComprovante(),
            categoria.getHorasMinimasComprovante(),
            categoria.getHorasMaximasComprovante(),
            categoria.isAtiva());
    }
}
