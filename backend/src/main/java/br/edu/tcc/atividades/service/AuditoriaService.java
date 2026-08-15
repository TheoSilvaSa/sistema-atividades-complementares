package br.edu.tcc.atividades.service;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import br.edu.tcc.atividades.domain.entity.LogAuditoria;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoAuditoria;
import br.edu.tcc.atividades.repository.LogAuditoriaRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuditoriaService {

    private final LogAuditoriaRepository logAuditoriaRepository;

    public void registrar(Usuario usuario, Protocolo protocolo, AcaoAuditoria acao, String justificativa,
                           HttpServletRequest request) {
        LogAuditoria log = LogAuditoria.builder()
            .usuario(usuario)
            .protocolo(protocolo)
            .acaoRealizada(acao)
            .justificativa(justificativa)
            .ipOrigem(extrairIp(request))
            .build();

        logAuditoriaRepository.save(log);
    }

    private String extrairIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(forwardedFor)) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
