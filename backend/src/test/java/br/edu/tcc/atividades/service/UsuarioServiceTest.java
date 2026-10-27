package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoUsuario;
import br.edu.tcc.atividades.dto.request.AlterarSenhaRequest;
import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.exception.RegraNegocioException;
import br.edu.tcc.atividades.repository.UsuarioRepository;

class UsuarioServiceTest {

    private static final String EMAIL = "usuario@teste.com";
    private static final String SENHA_ATUAL = "senhaAtual1";
    private static final String IP = "200.10.20.30";

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private UsuarioRepository usuarioRepository;
    private LogUsuarioService logUsuarioService;
    private UsuarioService usuarioService;
    private Usuario usuario;

    @BeforeEach
    void setUp() {
        usuarioRepository = mock(UsuarioRepository.class);
        logUsuarioService = mock(LogUsuarioService.class);
        usuarioService = new UsuarioService(usuarioRepository, passwordEncoder, logUsuarioService);

        usuario = Usuario.builder().id(1L).email(EMAIL).senhaHash(passwordEncoder.encode(SENHA_ATUAL)).build();
        when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario));
    }

    @Test
    void alterarSenha_comSenhaAtualCorreta_deveGravarNovoHash() {
        String hashAnterior = usuario.getSenhaHash();

        usuarioService.alterarSenha(EMAIL, new AlterarSenhaRequest(SENHA_ATUAL, "novaSenha2"), IP);

        assertThat(usuario.getSenhaHash()).isNotEqualTo(hashAnterior);
        assertThat(passwordEncoder.matches("novaSenha2", usuario.getSenhaHash())).isTrue();
        assertThat(passwordEncoder.matches(SENHA_ATUAL, usuario.getSenhaHash())).isFalse();
        verify(logUsuarioService).registrar(usuario, usuario, AcaoUsuario.SENHA_ALTERADA, IP);
    }

    @Test
    void alterarSenha_comSenhaAtualIncorreta_deveLancarRegraNegocioSemAlterarHash() {
        String hashAnterior = usuario.getSenhaHash();

        assertThatThrownBy(() -> usuarioService.alterarSenha(EMAIL, new AlterarSenhaRequest("errada123", "novaSenha2"), IP))
            .isInstanceOf(RegraNegocioException.class)
            .hasMessage("Senha atual incorreta.");
        assertThat(usuario.getSenhaHash()).isEqualTo(hashAnterior);
        verifyNoInteractions(logUsuarioService);
    }

    @Test
    void alterarSenha_comTrocaObrigatoriaPendente_deveDesligarAFlag() {
        usuario.setDeveTrocarSenha(true);

        usuarioService.alterarSenha(EMAIL, new AlterarSenhaRequest(SENHA_ATUAL, "novaSenha2"), IP);

        assertThat(usuario.isDeveTrocarSenha()).isFalse();
    }

    @Test
    void alterarSenha_comSenhaAtualIncorreta_deveManterATrocaObrigatoriaPendente() {
        usuario.setDeveTrocarSenha(true);

        assertThatThrownBy(() -> usuarioService.alterarSenha(EMAIL, new AlterarSenhaRequest("errada123", "novaSenha2"), IP))
            .isInstanceOf(RegraNegocioException.class);
        assertThat(usuario.isDeveTrocarSenha()).isTrue();
    }

    @Test
    void alterarSenha_comNovaSenhaIgualAAtual_deveLancarRegraNegocio() {
        assertThatThrownBy(() -> usuarioService.alterarSenha(EMAIL, new AlterarSenhaRequest(SENHA_ATUAL, SENHA_ATUAL), IP))
            .isInstanceOf(RegraNegocioException.class)
            .hasMessage("A nova senha deve ser diferente da atual.");
        verifyNoInteractions(logUsuarioService);
    }

    @Test
    void alterarSenha_comSenhaAtualForaDoPadraoNovo_deveAceitarQuandoCorreta() {
        usuario.setSenhaHash(passwordEncoder.encode("123"));

        usuarioService.alterarSenha(EMAIL, new AlterarSenhaRequest("123", "novaSenha2"), IP);

        assertThat(passwordEncoder.matches("novaSenha2", usuario.getSenhaHash())).isTrue();
    }

    @Test
    void alterarSenha_comNovaSenhaAcimaDe72Bytes_deveLancarRegraNegocio() {
        String novaSenha = "ç".repeat(40) + "1";

        assertThatThrownBy(() -> usuarioService.alterarSenha(EMAIL, new AlterarSenhaRequest(SENHA_ATUAL, novaSenha), IP))
            .isInstanceOf(RegraNegocioException.class)
            .hasMessageStartingWith("Nova senha muito longa.");
        verifyNoInteractions(logUsuarioService);
    }

    @Test
    void alterarSenha_comUsuarioInexistente_deveLancarRecursoNaoEncontrado() {
        when(usuarioRepository.findByEmail("outro@teste.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> usuarioService.alterarSenha("outro@teste.com", new AlterarSenhaRequest(SENHA_ATUAL, "novaSenha2"), IP))
            .isInstanceOf(RecursoNaoEncontradoException.class);
        verifyNoInteractions(logUsuarioService);
    }
}
