package br.edu.tcc.atividades.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

        long totalAlunos = usuarioRepository.countByRole(Role.ROLE_ALUNO);
        long totalAlunosAptos = usuarioRepository.contarAlunosAptos();
        long totalAlunosPendentes = totalAlunos - totalAlunosAptos;

        return new DashboardCoordenadorResponse(
            totalPendentes, totalEmAnalise, totalAprovados, totalRejeitados, totalAlunosAptos, totalAlunosPendentes);
    }
}
