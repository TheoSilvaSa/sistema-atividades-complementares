package br.edu.tcc.atividades.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.LogUsuario;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoUsuario;
import br.edu.tcc.atividades.repository.LogUsuarioRepository;
import lombok.RequiredArgsConstructor;

/**
 * Registra ações sobre usuários na mesma transação da ação (Propagation.MANDATORY): se o log
 * falhar, a ação é desfeita, e nenhuma ação sensível fica sem rastro.
 */
@Service
@RequiredArgsConstructor
public class LogUsuarioService {

    private final LogUsuarioRepository logUsuarioRepository;

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(Usuario autor, Usuario usuarioAlvo, AcaoUsuario acao, String ipOrigem) {
        logUsuarioRepository.save(LogUsuario.builder()
            .autor(autor)
            .usuarioAlvo(usuarioAlvo)
            .acao(acao)
            .ipOrigem(ipOrigem)
            .build());
    }
}
