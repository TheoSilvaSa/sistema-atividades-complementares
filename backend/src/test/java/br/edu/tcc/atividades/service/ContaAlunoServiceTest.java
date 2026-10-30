package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoUsuario;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.dto.response.SenhaRedefinidaResponse;
import br.edu.tcc.atividades.dto.response.StatusContaResponse;
import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.exception.RegraNegocioException;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.GeradorSenhaProvisoria;

class ContaAlunoServiceTest {

    private static final String EMAIL_COORDENADOR = "coord@teste.com";
    private static final String SENHA_GERADA = "Kx7mPq2rTz9w";
    private static final String IP = "200.10.20.30";
    private static final Instant AGORA = Instant.parse("2026-10-30T13:45:10.500Z");

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private UsuarioRepository usuarioRepository;
    private LogUsuarioService logUsuarioService;
    private ContaAlunoService service;
    private Usuario coordenador;
    private Usuario aluno;

    @BeforeEach
    void setUp() {
        usuarioRepository = mock(UsuarioRepository.class);
        logUsuarioService = mock(LogUsuarioService.class);
        GeradorSenhaProvisoria gerador = mock(GeradorSenhaProvisoria.class);
        when(gerador.gerar()).thenReturn(SENHA_GERADA);
        service = new ContaAlunoService(usuarioRepository, passwordEncoder, gerador, logUsuarioService,
            Clock.fixed(AGORA, ZoneOffset.UTC));

        coordenador = Usuario.builder().id(1L).email(EMAIL_COORDENADOR).role(Role.ROLE_COORDENADOR).build();
        aluno = Usuario.builder().id(10L).nome("Maria Souza").email("maria@fatesg.edu.br").matricula("2026-001")
            .role(Role.ROLE_ALUNO).senhaHash(passwordEncoder.encode("senhaAntiga1")).build();
        when(usuarioRepository.findByEmail(EMAIL_COORDENADOR)).thenReturn(Optional.of(coordenador));
        when(usuarioRepository.findById(10L)).thenReturn(Optional.of(aluno));
    }

    @Test
    void redefinirSenha_deveGravarHashDaNovaSenhaLigarAFlagERegistrarLog() {
        SenhaRedefinidaResponse resposta = service.redefinirSenha(10L, EMAIL_COORDENADOR, IP);

        assertThat(aluno.getSenhaHash()).isNotEqualTo(SENHA_GERADA);
        assertThat(passwordEncoder.matches(SENHA_GERADA, aluno.getSenhaHash())).isTrue();
        assertThat(passwordEncoder.matches("senhaAntiga1", aluno.getSenhaHash())).isFalse();
        assertThat(aluno.isDeveTrocarSenha()).isTrue();
        assertThat(aluno.getSessoesInvalidadasEm()).isEqualTo(AGORA);
        verify(logUsuarioService).registrar(coordenador, aluno, AcaoUsuario.SENHA_REDEFINIDA, IP);
        assertThat(resposta).isEqualTo(
            new SenhaRedefinidaResponse(10L, "Maria Souza", "maria@fatesg.edu.br", "2026-001", SENHA_GERADA));
    }

    @Test
    void redefinirSenha_comIdInexistente_deveLancarNaoEncontrado() {
        when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.redefinirSenha(99L, EMAIL_COORDENADOR, IP))
            .isInstanceOf(RecursoNaoEncontradoException.class)
            .hasMessage("Aluno não encontrado: id=99");
        verifyNoInteractions(logUsuarioService);
    }

    @Test
    void redefinirSenha_comIdDeCoordenador_deveLancarNaoEncontradoSemAlterarASenha() {
        Usuario outroCoordenador = Usuario.builder().id(2L).role(Role.ROLE_COORDENADOR).senhaHash("hash").build();
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(outroCoordenador));

        assertThatThrownBy(() -> service.redefinirSenha(2L, EMAIL_COORDENADOR, IP))
            .isInstanceOf(RecursoNaoEncontradoException.class)
            .hasMessage("Aluno não encontrado: id=2");
        assertThat(outroCoordenador.getSenhaHash()).isEqualTo("hash");
        assertThat(outroCoordenador.isDeveTrocarSenha()).isFalse();
        verifyNoInteractions(logUsuarioService);
    }

    @Test
    void redefinirSenha_deAlunoInativo_deveLancarRegraNegocioSemAlterarASenha() {
        aluno.setAtivo(false);
        String hashAnterior = aluno.getSenhaHash();

        assertThatThrownBy(() -> service.redefinirSenha(10L, EMAIL_COORDENADOR, IP))
            .isInstanceOf(RegraNegocioException.class)
            .hasMessage("Conta inativa. Reative a conta antes de redefinir a senha.");
        assertThat(aluno.getSenhaHash()).isEqualTo(hashAnterior);
        assertThat(aluno.getSessoesInvalidadasEm()).isNull();
        verifyNoInteractions(logUsuarioService);
    }

    @Test
    void inativar_quandoOUpdateMudaOEstado_deveInvalidarAsSessoesERegistrarLog() {
        when(usuarioRepository.inativarAluno(10L, AGORA)).thenReturn(1);

        StatusContaResponse resposta = service.inativar(10L, EMAIL_COORDENADOR, IP);

        verify(logUsuarioService).registrar(coordenador, aluno, AcaoUsuario.CONTA_INATIVADA, IP);
        assertThat(resposta).isEqualTo(new StatusContaResponse(10L, "Maria Souza", "maria@fatesg.edu.br", "2026-001", false));
    }

    @Test
    void inativar_contaJaInativa_naoDeveRegistrarLog() {
        when(usuarioRepository.inativarAluno(10L, AGORA)).thenReturn(0);

        assertThat(service.inativar(10L, EMAIL_COORDENADOR, IP).ativo()).isFalse();
        verifyNoInteractions(logUsuarioService);
    }

    @Test
    void reativar_quandoOUpdateMudaOEstado_deveRegistrarLog() {
        when(usuarioRepository.reativarAluno(10L)).thenReturn(1);

        assertThat(service.reativar(10L, EMAIL_COORDENADOR, IP).ativo()).isTrue();
        verify(logUsuarioService).registrar(coordenador, aluno, AcaoUsuario.CONTA_REATIVADA, IP);
    }

    @Test
    void reativar_contaJaAtiva_naoDeveRegistrarLog() {
        when(usuarioRepository.reativarAluno(10L)).thenReturn(0);

        assertThat(service.reativar(10L, EMAIL_COORDENADOR, IP).ativo()).isTrue();
        verifyNoInteractions(logUsuarioService);
    }

    @Test
    void inativar_comIdDeCoordenador_deveLancarNaoEncontradoSemExecutarOUpdate() {
        when(usuarioRepository.findById(2L))
            .thenReturn(Optional.of(Usuario.builder().id(2L).role(Role.ROLE_COORDENADOR).build()));

        assertThatThrownBy(() -> service.inativar(2L, EMAIL_COORDENADOR, IP))
            .isInstanceOf(RecursoNaoEncontradoException.class)
            .hasMessage("Aluno não encontrado: id=2");
        verify(usuarioRepository, never()).inativarAluno(anyLong(), any());
        verifyNoInteractions(logUsuarioService);
    }

    @Test
    void toStringDaResposta_naoDeveExporASenha() {
        SenhaRedefinidaResponse resposta = new SenhaRedefinidaResponse(10L, "Maria", "maria@fatesg.edu.br", "2026-001",
            SENHA_GERADA);

        assertThat(resposta.toString()).doesNotContain(SENHA_GERADA).contains("senhaProvisoria=***");
    }
}
