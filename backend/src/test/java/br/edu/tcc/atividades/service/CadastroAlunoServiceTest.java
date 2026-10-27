package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.util.Optional;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoUsuario;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.dto.request.CadastrarAlunoRequest;
import br.edu.tcc.atividades.dto.response.AlunoCadastradoResponse;
import br.edu.tcc.atividades.exception.CampoRegraNegocioException;
import br.edu.tcc.atividades.repository.CursoRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.GeradorSenhaProvisoria;

class CadastroAlunoServiceTest {

    private static final String EMAIL_COORDENADOR = "coord@teste.com";
    private static final String SENHA_GERADA = "Kx7mPq2rTz9w";
    private static final String IP = "200.10.20.30";

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private UsuarioRepository usuarioRepository;
    private CursoRepository cursoRepository;
    private LogUsuarioService logUsuarioService;
    private CadastroAlunoService service;
    private Usuario coordenador;
    private Curso curso;

    @BeforeEach
    void setUp() {
        usuarioRepository = mock(UsuarioRepository.class);
        cursoRepository = mock(CursoRepository.class);
        logUsuarioService = mock(LogUsuarioService.class);
        GeradorSenhaProvisoria gerador = mock(GeradorSenhaProvisoria.class);
        when(gerador.gerar()).thenReturn(SENHA_GERADA);
        service = new CadastroAlunoService(usuarioRepository, cursoRepository, passwordEncoder, gerador, logUsuarioService);

        coordenador = Usuario.builder().id(1L).email(EMAIL_COORDENADOR).role(Role.ROLE_COORDENADOR).build();
        curso = Curso.builder().id(5L).nome("Análise e Desenvolvimento de Sistemas").cargaHorariaComplementarExigida(200).build();
        when(usuarioRepository.findByEmail(EMAIL_COORDENADOR)).thenReturn(Optional.of(coordenador));
        when(cursoRepository.findById(5L)).thenReturn(Optional.of(curso));
        when(usuarioRepository.saveAndFlush(any(Usuario.class))).thenAnswer(invocacao -> {
            Usuario salvo = invocacao.getArgument(0);
            salvo.setId(99L);
            return salvo;
        });
    }

    @Test
    void cadastrar_deveGravarAlunoComHashCursoERoleAlunoERegistrarLog() {
        AlunoCadastradoResponse resposta = service.cadastrar(request(), EMAIL_COORDENADOR, IP);

        ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).saveAndFlush(captor.capture());
        Usuario aluno = captor.getValue();
        assertThat(aluno.getRole()).isEqualTo(Role.ROLE_ALUNO);
        assertThat(aluno.getCurso()).isSameAs(curso);
        assertThat(aluno.getEmail()).isEqualTo("maria@fatesg.edu.br");
        assertThat(aluno.getSenhaHash()).isNotEqualTo(SENHA_GERADA);
        assertThat(passwordEncoder.matches(SENHA_GERADA, aluno.getSenhaHash())).isTrue();
        verify(logUsuarioService).registrar(coordenador, aluno, AcaoUsuario.ALUNO_CADASTRADO, IP);

        assertThat(resposta).isEqualTo(new AlunoCadastradoResponse(99L, "Maria Souza", "maria@fatesg.edu.br",
            "2026-001", 5L, "Análise e Desenvolvimento de Sistemas", SENHA_GERADA));
    }

    @Test
    void cadastrar_deveCriarAlunoObrigadoATrocarASenhaProvisoria() {
        service.cadastrar(request(), EMAIL_COORDENADOR, IP);

        ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().isDeveTrocarSenha()).isTrue();
    }

    @Test
    void cadastrar_comEmailJaCadastrado_deveRecusarNoCampoEmail() {
        when(usuarioRepository.existsByEmailIgnoreCase("maria@fatesg.edu.br")).thenReturn(true);

        assertThatThrownBy(() -> service.cadastrar(request(), EMAIL_COORDENADOR, IP))
            .isInstanceOfSatisfying(CampoRegraNegocioException.class, ex -> assertThat(ex.getCampo()).isEqualTo("email"))
            .hasMessage("Já existe um usuário cadastrado com este e-mail.");
        verify(usuarioRepository, never()).saveAndFlush(any());
        verifyNoInteractions(logUsuarioService);
    }

    @Test
    void cadastrar_comMatriculaJaCadastrada_deveRecusarNoCampoMatricula() {
        when(usuarioRepository.existsByMatriculaIgnoreCase("2026-001")).thenReturn(true);

        assertThatThrownBy(() -> service.cadastrar(request(), EMAIL_COORDENADOR, IP))
            .isInstanceOfSatisfying(CampoRegraNegocioException.class, ex -> assertThat(ex.getCampo()).isEqualTo("matricula"))
            .hasMessage("Já existe um usuário cadastrado com esta matrícula.");
        verify(usuarioRepository, never()).saveAndFlush(any());
        verifyNoInteractions(logUsuarioService);
    }

    @Test
    void cadastrar_comCursoInexistente_deveRecusarNoCampoCursoId() {
        CadastrarAlunoRequest request = new CadastrarAlunoRequest("Maria Souza", "maria@fatesg.edu.br", "2026-001", 404L);

        assertThatThrownBy(() -> service.cadastrar(request, EMAIL_COORDENADOR, IP))
            .isInstanceOfSatisfying(CampoRegraNegocioException.class, ex -> assertThat(ex.getCampo()).isEqualTo("cursoId"))
            .hasMessage("Curso não encontrado.");
        verify(usuarioRepository, never()).saveAndFlush(any());
        verifyNoInteractions(logUsuarioService);
    }

    @Test
    void cadastrar_comViolacaoDaConstraintDeEmailNoInsert_deveRecusarNoCampoEmailSemExporASenha() {
        when(usuarioRepository.saveAndFlush(any(Usuario.class))).thenThrow(violacao(CadastroAlunoService.CONSTRAINT_EMAIL));

        assertThatThrownBy(() -> service.cadastrar(request(), EMAIL_COORDENADOR, IP))
            .isInstanceOfSatisfying(CampoRegraNegocioException.class, ex -> assertThat(ex.getCampo()).isEqualTo("email"))
            .message().doesNotContain(SENHA_GERADA);
        verifyNoInteractions(logUsuarioService);
    }

    @Test
    void cadastrar_comViolacaoDaConstraintDeMatriculaNoInsert_deveRecusarNoCampoMatricula() {
        when(usuarioRepository.saveAndFlush(any(Usuario.class))).thenThrow(violacao(CadastroAlunoService.CONSTRAINT_MATRICULA));

        assertThatThrownBy(() -> service.cadastrar(request(), EMAIL_COORDENADOR, IP))
            .isInstanceOfSatisfying(CampoRegraNegocioException.class, ex -> assertThat(ex.getCampo()).isEqualTo("matricula"));
        verifyNoInteractions(logUsuarioService);
    }

    @Test
    void cadastrar_comOutraViolacaoDeIntegridade_devePropagarAExcecaoOriginal() {
        DataIntegrityViolationException original = violacao("fk_usuario_curso");
        when(usuarioRepository.saveAndFlush(any(Usuario.class))).thenThrow(original);

        assertThatThrownBy(() -> service.cadastrar(request(), EMAIL_COORDENADOR, IP)).isSameAs(original);
        verifyNoInteractions(logUsuarioService);
    }

    @Test
    void toStringDaResposta_naoDeveExporASenha() {
        AlunoCadastradoResponse resposta = service.cadastrar(request(), EMAIL_COORDENADOR, IP);

        assertThat(resposta.toString()).doesNotContain(SENHA_GERADA).contains("senhaProvisoria=***");
    }

    private CadastrarAlunoRequest request() {
        return new CadastrarAlunoRequest(" Maria Souza ", " Maria@Fatesg.EDU.br ", " 2026-001 ", 5L);
    }

    private static DataIntegrityViolationException violacao(String constraint) {
        return new DataIntegrityViolationException("could not execute statement",
            new ConstraintViolationException("duplicate key", new SQLException("duplicate key"), constraint));
    }
}
