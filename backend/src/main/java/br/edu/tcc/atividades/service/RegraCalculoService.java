package br.edu.tcc.atividades.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.StatusPreliminarSugestao;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.dto.response.SugestaoAproveitamentoResponse;
import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.exception.RegraNegocioException;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.service.strategy.ContextoCalculoAproveitamento;
import br.edu.tcc.atividades.service.strategy.RegraAproveitamentoStrategy;
import br.edu.tcc.atividades.service.strategy.ResultadoCalculoCategoria;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class RegraCalculoService {

    private final CategoriaAtividadeRepository categoriaAtividadeRepository;
    private final UsuarioRepository usuarioRepository;
    private final ProtocoloRepository protocoloRepository;
    private final RegraAproveitamentoStrategy regraAproveitamentoStrategy;

    @Transactional(readOnly = true)
    public SugestaoAproveitamentoResponse calcular(Long alunoId, Long categoriaId, Integer cargaHorariaLida) {
        CategoriaAtividade categoria = categoriaAtividadeRepository.findById(categoriaId)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Categoria não encontrada: id=" + categoriaId));

        if (!categoria.isAtiva()) {
            throw new RegraNegocioException(
                "Categoria '" + categoria.getNome() + "' está inativa e não pode receber novas submissões.");
        }

        Usuario aluno = usuarioRepository.findById(alunoId)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Aluno não encontrado: id=" + alunoId));

        if (aluno.getCurso() == null) {
            throw new RegraNegocioException("Aluno '" + aluno.getNome() + "' não possui curso vinculado.");
        }

        BigDecimal horasAcumuladasNaCategoria = Objects.requireNonNullElse(
            protocoloRepository.somarHorasAprovadasPorCategoria(alunoId, categoriaId, StatusProtocolo.APROVADO), BigDecimal.ZERO);
        BigDecimal horasAcumuladasTotalCurso = Objects.requireNonNullElse(
            protocoloRepository.somarHorasAprovadasPorAluno(alunoId, StatusProtocolo.APROVADO), BigDecimal.ZERO);
        Integer cargaHorariaComplementarExigida = aluno.getCurso().getCargaHorariaComplementarExigida();

        if (cargaHorariaComplementarExigida == null || cargaHorariaComplementarExigida <= 0) {
            throw new RegraNegocioException(
                "Curso do aluno '" + aluno.getNome() + "' não possui carga horária complementar exigida configurada.");
        }

        ContextoCalculoAproveitamento contexto = new ContextoCalculoAproveitamento(
            cargaHorariaLida, categoria, horasAcumuladasNaCategoria, horasAcumuladasTotalCurso, cargaHorariaComplementarExigida);

        ResultadoCalculoCategoria resultadoCategoria = regraAproveitamentoStrategy.calcular(contexto);

        BigDecimal saldoCurricularAntes = BigDecimal.valueOf(cargaHorariaComplementarExigida)
            .subtract(horasAcumuladasTotalCurso)
            .max(BigDecimal.ZERO);
        boolean cargaCurricularAtingida = saldoCurricularAntes.compareTo(BigDecimal.ZERO) <= 0;

        BigDecimal horasAproveitaveisFinal = resultadoCategoria.horasAproveitaveis().min(saldoCurricularAntes);

        StatusPreliminarSugestao status = determinarStatus(
            resultadoCategoria.abaixoDoPiso(), resultadoCategoria.tetoCategoriaExcedido(), cargaCurricularAtingida);

        BigDecimal saldoRestanteCategoria = categoria.getTetoHoras() == null
            ? null
            : BigDecimal.valueOf(categoria.getTetoHoras())
                .subtract(horasAcumuladasNaCategoria)
                .subtract(horasAproveitaveisFinal)
                .max(BigDecimal.ZERO)
                .setScale(0, RoundingMode.FLOOR);
        BigDecimal saldoRestanteCurso = BigDecimal.valueOf(cargaHorariaComplementarExigida)
            .subtract(horasAcumuladasTotalCurso)
            .subtract(horasAproveitaveisFinal)
            .max(BigDecimal.ZERO)
            .setScale(0, RoundingMode.FLOOR);

        return new SugestaoAproveitamentoResponse(horasAproveitaveisFinal, status, saldoRestanteCategoria, saldoRestanteCurso);
    }

    private StatusPreliminarSugestao determinarStatus(boolean abaixoDoPiso, boolean tetoCategoriaExcedido,
                                                        boolean cargaCurricularAtingida) {
        if (abaixoDoPiso) {
            return StatusPreliminarSugestao.ABAIXO_DO_MINIMO_EXIGIDO;
        }
        if (tetoCategoriaExcedido) {
            return StatusPreliminarSugestao.TETO_CATEGORIA_EXCEDIDO;
        }
        if (cargaCurricularAtingida) {
            return StatusPreliminarSugestao.CARGA_CURRICULAR_ATINGIDA;
        }
        return StatusPreliminarSugestao.SUGERIDO_APROVADO;
    }
}
