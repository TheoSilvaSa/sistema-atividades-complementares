package br.edu.tcc.atividades.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.dto.response.DashboardCoordenadorResponse;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CoordenacaoDashboardService {

    private final ProtocoloRepository protocoloRepository;
    private final UsuarioRepository usuarioRepository;

    @Transactional(readOnly = true)
    public DashboardCoordenadorResponse dashboard() {
        long totalPendentes = protocoloRepository.countByStatus(StatusProtocolo.AGUARDANDO_AUDITORIA);
        long totalEmAnalise = protocoloRepository.countByStatus(StatusProtocolo.REVISAO_NECESSARIA);
        long totalAprovados = protocoloRepository.countByStatus(StatusProtocolo.APROVADO);
        long totalRejeitados = protocoloRepository.countByStatus(StatusProtocolo.REJEITADO);

        List<Usuario> alunos = usuarioRepository.findByRole(Role.ROLE_ALUNO);
        long totalAlunosAptos = alunos.stream()
            .filter(aluno -> aluno.getCurso() != null)
            .filter(this::estaApto)
            .count();
        long totalAlunosPendentes = alunos.size() - totalAlunosAptos;

        return new DashboardCoordenadorResponse(
            totalPendentes, totalEmAnalise, totalAprovados, totalRejeitados, totalAlunosAptos, totalAlunosPendentes);
    }

    private boolean estaApto(Usuario aluno) {
        Integer cargaHorariaComplementarExigida = aluno.getCurso().getCargaHorariaComplementarExigida();
        if (cargaHorariaComplementarExigida == null || cargaHorariaComplementarExigida <= 0) {
            return false;
        }
        BigDecimal totalAprovado = Objects.requireNonNullElse(
            protocoloRepository.somarHorasAprovadasPorAluno(aluno.getId(), StatusProtocolo.APROVADO), BigDecimal.ZERO);
        BigDecimal cargaExigida = BigDecimal.valueOf(cargaHorariaComplementarExigida);
        return totalAprovado.compareTo(cargaExigida) >= 0;
    }
}
