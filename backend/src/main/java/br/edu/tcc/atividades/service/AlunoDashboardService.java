package br.edu.tcc.atividades.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.SituacaoAluno;
import br.edu.tcc.atividades.dto.response.CategoriaProgressoResponse;
import br.edu.tcc.atividades.dto.response.DashboardAlunoResponse;
import br.edu.tcc.atividades.dto.response.HorasPorEixoResponse;
import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.exception.RegraNegocioException;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.repository.projection.ProgressoCategoriaAluno;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AlunoDashboardService {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private final UsuarioRepository usuarioRepository;
    private final CategoriaAtividadeRepository categoriaAtividadeRepository;

    @Transactional(readOnly = true)
    public DashboardAlunoResponse dashboard(String emailAluno) {
        Usuario aluno = usuarioRepository.findByEmail(emailAluno)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado: " + emailAluno));
        if (aluno.getCurso() == null) {
            throw new RegraNegocioException("Aluno '" + aluno.getNome() + "' não possui curso vinculado.");
        }

        List<ProgressoCategoriaAluno> progresso = categoriaAtividadeRepository.listarProgressoDoAluno(aluno.getId()).stream()
            .sorted(Comparator.comparing(ProgressoCategoriaAluno::eixoAcademico))
            .toList();

        Integer cargaExigida = aluno.getCurso().getCargaHorariaComplementarExigida();
        BigDecimal horasAprovadas = somarHoras(progresso);
        BigDecimal totalAproveitado = truncar(horasAprovadas);
        BigDecimal percentualConcluido = cargaExigida == null || cargaExigida <= 0
            ? BigDecimal.ZERO
            : totalAproveitado.multiply(CEM).divide(BigDecimal.valueOf(cargaExigida), 0, RoundingMode.FLOOR);

        return new DashboardAlunoResponse(
            cargaExigida,
            totalAproveitado,
            percentualConcluido,
            SituacaoAluno.de(cargaExigida, horasAprovadas),
            horasPorEixo(progresso),
            progresso.stream().map(AlunoDashboardService::paraResponse).toList());
    }

    private static List<HorasPorEixoResponse> horasPorEixo(List<ProgressoCategoriaAluno> progresso) {
        Map<EixoAcademico, List<ProgressoCategoriaAluno>> porEixo = progresso.stream()
            .collect(Collectors.groupingBy(ProgressoCategoriaAluno::eixoAcademico));
        return Arrays.stream(EixoAcademico.values())
            .map(eixo -> new HorasPorEixoResponse(eixo, truncar(somarHoras(porEixo.getOrDefault(eixo, List.of())))))
            .toList();
    }

    private static CategoriaProgressoResponse paraResponse(ProgressoCategoriaAluno categoria) {
        BigDecimal horas = truncar(categoria.horasAprovadas());
        Integer teto = categoria.tetoHoras();
        BigDecimal horasRestantes = teto == null ? null : BigDecimal.valueOf(teto).subtract(horas).max(BigDecimal.ZERO);
        boolean limiteAtingido = teto != null && horas.compareTo(BigDecimal.valueOf(teto)) >= 0;

        return new CategoriaProgressoResponse(
            categoria.categoriaId(),
            categoria.nome(),
            categoria.eixoAcademico(),
            teto,
            horas,
            horasRestantes,
            limiteAtingido,
            limiteComprovantes(categoria),
            categoria.emAnalise(),
            categoria.ativa());
    }

    private static Integer limiteComprovantes(ProgressoCategoriaAluno categoria) {
        BigDecimal horasFixas = categoria.horasFixasPorComprovante();
        if (categoria.modoCalculo() != ModoCalculoCategoria.HORAS_FIXAS || categoria.tetoHoras() == null
            || horasFixas == null || horasFixas.signum() <= 0) {
            return null;
        }
        BigDecimal[] divisao = BigDecimal.valueOf(categoria.tetoHoras()).divideAndRemainder(horasFixas);
        return divisao[1].signum() == 0 ? divisao[0].intValueExact() : null;
    }

    private static BigDecimal somarHoras(List<ProgressoCategoriaAluno> progresso) {
        return progresso.stream()
            .map(ProgressoCategoriaAluno::horasAprovadas)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal truncar(BigDecimal horas) {
        return horas.setScale(0, RoundingMode.FLOOR);
    }
}
