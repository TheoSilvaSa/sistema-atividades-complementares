package br.edu.tcc.atividades.service;

import java.time.Clock;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoUsuario;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.dto.response.SenhaRedefinidaResponse;
import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.GeradorSenhaProvisoria;
import lombok.RequiredArgsConstructor;

/**
 * Ações da coordenação sobre a conta de um aluno. Só alteram os dados de acesso: protocolos, documentos,
 * horas e notificações do aluno ficam intactos.
 */
@Service
@RequiredArgsConstructor
public class ContaAlunoService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final GeradorSenhaProvisoria geradorSenhaProvisoria;
    private final LogUsuarioService logUsuarioService;
    private final Clock clock;

    /**
     * Id de coordenador responde como inexistente, para não revelar que o id existe. As sessões abertas do aluno
     * deixam de valer: a próxima requisição com o token antigo recebe 401 SESSAO_EXPIRADA.
     */
    @Transactional
    public SenhaRedefinidaResponse redefinirSenha(Long alunoId, String emailCoordenador, String ipOrigem) {
        Usuario coordenador = usuarioRepository.findByEmail(emailCoordenador)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));
        Usuario aluno = usuarioRepository.findById(alunoId)
            .filter(usuario -> usuario.getRole() == Role.ROLE_ALUNO)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Aluno não encontrado: id=" + alunoId));

        String senhaProvisoria = geradorSenhaProvisoria.gerar();
        aluno.setSenhaHash(passwordEncoder.encode(senhaProvisoria));
        aluno.setDeveTrocarSenha(true);
        aluno.setSessoesInvalidadasEm(clock.instant());
        logUsuarioService.registrar(coordenador, aluno, AcaoUsuario.SENHA_REDEFINIDA, ipOrigem);

        return new SenhaRedefinidaResponse(aluno.getId(), aluno.getNome(), aluno.getEmail(), aluno.getMatricula(),
            senhaProvisoria);
    }
}
