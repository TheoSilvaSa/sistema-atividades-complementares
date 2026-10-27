package br.edu.tcc.atividades.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.repository.projection.EstadoAcessoUsuario;

class JwtAuthenticationFilterTest {

    private static final String EMAIL = "aluno@teste.com";
    private static final String SEGREDO = "chave-de-teste-com-pelo-menos-32-caracteres";

    private final JwtTokenProvider jwtTokenProvider = new JwtTokenProvider(SEGREDO, 60_000);
    private UsuarioRepository usuarioRepository;
    private JwtAuthenticationFilter filtro;

    @BeforeEach
    void setUp() {
        usuarioRepository = mock(UsuarioRepository.class);
        filtro = new JwtAuthenticationFilter(jwtTokenProvider, usuarioRepository);
    }

    @AfterEach
    void limparContexto() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void comFlagDesligada_deveAutenticarComARoleDoToken() throws Exception {
        when(usuarioRepository.buscarEstadoAcesso(EMAIL)).thenReturn(Optional.of(new EstadoAcessoUsuario(false)));

        assertThat(autoridadesApos(tokenAluno())).containsExactly(Role.ROLE_ALUNO.name());
    }

    @Test
    void comFlagLigada_deveAutenticarSoComAAutoridadeDeTrocaDeSenha() throws Exception {
        when(usuarioRepository.buscarEstadoAcesso(EMAIL)).thenReturn(Optional.of(new EstadoAcessoUsuario(true)));

        assertThat(autoridadesApos(tokenAluno())).containsExactly(TrocaSenhaObrigatoria.AUTORIDADE);
        assertThat(SecurityContextHolder.getContext().getAuthentication().getName()).isEqualTo(EMAIL);
    }

    @Test
    void semUsuarioNoBanco_deveManterOComportamentoAnterior() throws Exception {
        when(usuarioRepository.buscarEstadoAcesso(EMAIL)).thenReturn(Optional.empty());

        assertThat(autoridadesApos(tokenAluno())).containsExactly(Role.ROLE_ALUNO.name());
    }

    @Test
    void comTokenInvalido_naoDeveAutenticarNemConsultarOBanco() throws Exception {
        MockHttpServletRequest requisicao = new MockHttpServletRequest();
        requisicao.addHeader("Authorization", "Bearer token.invalido");

        filtro.doFilter(requisicao, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verifyNoInteractions(usuarioRepository);
    }

    private String tokenAluno() {
        return jwtTokenProvider.gerarToken(EMAIL, Role.ROLE_ALUNO);
    }

    private List<String> autoridadesApos(String token) throws Exception {
        MockHttpServletRequest requisicao = new MockHttpServletRequest();
        requisicao.addHeader("Authorization", "Bearer " + token);

        filtro.doFilter(requisicao, new MockHttpServletResponse(), new MockFilterChain());

        Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
        return autenticacao.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
    }
}
