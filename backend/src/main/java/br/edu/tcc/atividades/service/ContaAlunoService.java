package br.edu.tcc.atividades.service;

import java.time.Clock;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoUsuario;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.dto.response.SenhaRedefinidaResponse;
import br.edu.tcc.atividades.dto.response.StatusContaResponse;
import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.exception.RegraNegocioException;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.GeradorSenhaProvisoria;
import lombok.RequiredArgsConstructor;

/**
 * Ações da coordenação sobre a conta de um aluno. Só alteram os dados de acesso: protocolos, documentos,
 * horas e notificações do aluno ficam intactos. Id de coordenador responde como inexistente, para não revelar que
 * o id existe e para nenhum coordenador poder ser inativado.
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
     * As sessões abertas do aluno deixam de valer: a próxima requisição com o token antigo recebe 401
     * SESSAO_EXPIRADA. Conta inativa é recusada, porque a senha gerada não serviria para entrar.
     */
    @Transactional
    public SenhaRedefinidaResponse redefinirSenha(Long alunoId, String emailCoordenador, String ipOrigem) {
        Usuario coordenador = buscarCoordenador(emailCoordenador);
        Usuario aluno = buscarAluno(alunoId);
        if (!aluno.isAtivo()) {
            throw new RegraNegocioException("Conta inativa. Reative a conta antes de redefinir a senha.");
        }

        String senhaProvisoria = geradorSenhaProvisoria.gerar();
        aluno.setSenhaHash(passwordEncoder.encode(senhaProvisoria));
        aluno.setDeveTrocarSenha(true);
        aluno.setSessoesInvalidadasEm(clock.instant());
        logUsuarioService.registrar(coordenador, aluno, AcaoUsuario.SENHA_REDEFINIDA, ipOrigem);

        return new SenhaRedefinidaResponse(aluno.getId(), aluno.getNome(), aluno.getEmail(), aluno.getMatricula(),
            senhaProvisoria);
    }

    /**
     * Idempotente: conta já inativa responde com o estado atual, sem novo log. O UPDATE condicional decide quem
     * mudou o estado, então duas inativações simultâneas geram um único log. Também invalida as sessões, para um
     * token copiado antes não voltar a valer numa reativação.
     */
    @Transactional
    public StatusContaResponse inativar(Long alunoId, String emailCoordenador, String ipOrigem) {
        Usuario coordenador = buscarCoordenador(emailCoordenador);
        Usuario aluno = buscarAluno(alunoId);

        if (usuarioRepository.inativarAluno(alunoId, clock.instant()) == 1) {
            logUsuarioService.registrar(coordenador, aluno, AcaoUsuario.CONTA_INATIVADA, ipOrigem);
        }
        return statusDa(aluno, false);
    }

    /** Devolve o acesso com a mesma senha. Idempotente como a inativação. */
    @Transactional
    public StatusContaResponse reativar(Long alunoId, String emailCoordenador, String ipOrigem) {
        Usuario coordenador = buscarCoordenador(emailCoordenador);
        Usuario aluno = buscarAluno(alunoId);

        if (usuarioRepository.reativarAluno(alunoId) == 1) {
            logUsuarioService.registrar(coordenador, aluno, AcaoUsuario.CONTA_REATIVADA, ipOrigem);
        }
        return statusDa(aluno, true);
    }

    private Usuario buscarCoordenador(String emailCoordenador) {
        return usuarioRepository.findByEmail(emailCoordenador)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));
    }

    private Usuario buscarAluno(Long alunoId) {
        return usuarioRepository.findById(alunoId)
            .filter(usuario -> usuario.getRole() == Role.ROLE_ALUNO)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Aluno não encontrado: id=" + alunoId));
    }

    private static StatusContaResponse statusDa(Usuario aluno, boolean ativo) {
        return new StatusContaResponse(aluno.getId(), aluno.getNome(), aluno.getEmail(), aluno.getMatricula(), ativo);
    }
}
