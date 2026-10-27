package br.edu.tcc.atividades.service;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoUsuario;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.dto.request.CadastrarAlunoRequest;
import br.edu.tcc.atividades.dto.response.AlunoCadastradoResponse;
import br.edu.tcc.atividades.exception.CampoRegraNegocioException;
import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.repository.CursoRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.GeradorSenhaProvisoria;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CadastroAlunoService {

    static final String CONSTRAINT_EMAIL = "uk_usuario_email";
    static final String CONSTRAINT_MATRICULA = "uk_usuario_matricula";

    private final UsuarioRepository usuarioRepository;
    private final CursoRepository cursoRepository;
    private final PasswordEncoder passwordEncoder;
    private final GeradorSenhaProvisoria geradorSenhaProvisoria;
    private final LogUsuarioService logUsuarioService;

    @Transactional
    public AlunoCadastradoResponse cadastrar(CadastrarAlunoRequest request, String emailCoordenador, String ipOrigem) {
        Usuario coordenador = usuarioRepository.findByEmail(emailCoordenador)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));

        if (usuarioRepository.existsByEmailIgnoreCase(request.email())) {
            throw emailDuplicado();
        }
        if (usuarioRepository.existsByMatriculaIgnoreCase(request.matricula())) {
            throw matriculaDuplicada();
        }
        Curso curso = cursoRepository.findById(request.cursoId())
            .orElseThrow(() -> new CampoRegraNegocioException("cursoId", "Curso não encontrado."));

        String senhaProvisoria = geradorSenhaProvisoria.gerar();
        Usuario aluno = salvar(Usuario.builder()
            .nome(request.nome())
            .email(request.email())
            .matricula(request.matricula())
            .curso(curso)
            .role(Role.ROLE_ALUNO)
            .senhaHash(passwordEncoder.encode(senhaProvisoria))
            .deveTrocarSenha(true)
            .build());

        logUsuarioService.registrar(coordenador, aluno, AcaoUsuario.ALUNO_CADASTRADO, ipOrigem);

        return new AlunoCadastradoResponse(aluno.getId(), aluno.getNome(), aluno.getEmail(), aluno.getMatricula(),
            curso.getId(), curso.getNome(), senhaProvisoria);
    }

    /** Cobre o cadastro concorrente: dois envios passam pela verificação prévia e só um insere. */
    private Usuario salvar(Usuario aluno) {
        try {
            return usuarioRepository.saveAndFlush(aluno);
        } catch (DataIntegrityViolationException ex) {
            String constraint = nomeDaConstraint(ex);
            if (CONSTRAINT_EMAIL.equalsIgnoreCase(constraint)) {
                throw emailDuplicado();
            }
            if (CONSTRAINT_MATRICULA.equalsIgnoreCase(constraint)) {
                throw matriculaDuplicada();
            }
            throw ex;
        }
    }

    private static String nomeDaConstraint(DataIntegrityViolationException ex) {
        for (Throwable causa = ex; causa != null; causa = causa.getCause()) {
            if (causa instanceof ConstraintViolationException violacao) {
                return violacao.getConstraintName();
            }
        }
        return null;
    }

    private static CampoRegraNegocioException emailDuplicado() {
        return new CampoRegraNegocioException("email", "Já existe um usuário cadastrado com este e-mail.");
    }

    private static CampoRegraNegocioException matriculaDuplicada() {
        return new CampoRegraNegocioException("matricula", "Já existe um usuário cadastrado com esta matrícula.");
    }
}
