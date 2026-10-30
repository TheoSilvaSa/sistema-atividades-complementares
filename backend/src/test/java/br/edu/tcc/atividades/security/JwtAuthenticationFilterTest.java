package br.edu.tcc.atividades.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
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
        estado(false, null);

        assertThat(autoridadesApos(tokenAluno())).containsExactly(Role.ROLE_ALUNO.name());
    }

    @Test
    void comFlagLigada_deveAutenticarSoComAAutoridadeDeTrocaDeSenha() throws Exception {
        estado(true, null);

        assertThat(autoridadesApos(tokenAluno())).containsExactly(TrocaSenhaObrigatoria.AUTORIDADE);
        assertThat(SecurityContextHolder.getContext().getAuthentication().getName()).isEqualTo(EMAIL);
    }

    @Test
    void semUsuarioNoBanco_naoDeveAutenticarNemGravarMotivo() throws Exception {
        when(usuarioRepository.buscarEstadoAcesso(EMAIL)).thenReturn(Optional.empty());

        MockHttpServletRequest requisicao = filtrar(tokenAluno());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(requisicao.getAttribute(MotivoRecusaSessao.ATRIBUTO)).isNull();
    }

    @Test
    void comTokenInvalido_naoDeveAutenticarNemConsultarOBanco() throws Exception {
        filtrar("token.invalido");

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verifyNoInteractions(usuarioRepository);
    }

    @Test
    void tokenEmitidoNoMesmoSegundoDaInvalidacao_deveSerAceito() throws Exception {
        String token = tokenAluno();
        estado(false, jwtTokenProvider.getEmitidoEm(token).plusMillis(999));

        assertThat(autoridadesApos(token)).containsExactly(Role.ROLE_ALUNO.name());
    }

    @Test
    void tokenEmitidoNoSegundoAnteriorAInvalidacao_deveSerRecusadoComSessaoExpirada() throws Exception {
        String token = tokenAluno();
        estado(false, jwtTokenProvider.getEmitidoEm(token).plusMillis(1000));

        MockHttpServletRequest requisicao = filtrar(token);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(requisicao.getAttribute(MotivoRecusaSessao.ATRIBUTO)).isEqualTo(MotivoRecusaSessao.SESSAO_EXPIRADA);
    }

    @Test
    void sessaoInvalidada_devePrevalecerSobreATrocaPendente() throws Exception {
        String token = tokenAluno();
        estado(true, jwtTokenProvider.getEmitidoEm(token).plusSeconds(5));

        MockHttpServletRequest requisicao = filtrar(token);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(requisicao.getAttribute(MotivoRecusaSessao.ATRIBUTO)).isEqualTo(MotivoRecusaSessao.SESSAO_EXPIRADA);
    }

    @Test
    void falhaNaConsultaDeEstado_devePropagarSemAutenticar() {
        when(usuarioRepository.buscarEstadoAcesso(EMAIL))
            .thenThrow(new DataAccessResourceFailureException("banco fora do ar"));

        assertThatThrownBy(() -> filtrar(tokenAluno())).isInstanceOf(DataAccessResourceFailureException.class);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void contaInativa_naoDeveAutenticarEDeveGravarOMotivo() throws Exception {
        estadoInativo(false, null);

        MockHttpServletRequest requisicao = filtrar(tokenAluno());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(requisicao.getAttribute(MotivoRecusaSessao.ATRIBUTO)).isEqualTo(MotivoRecusaSessao.CONTA_INATIVA);
    }

    @Test
    void contaInativa_devePrevalecerSobreSessaoInvalidadaETrocaPendente() throws Exception {
        String token = tokenAluno();
        estadoInativo(true, jwtTokenProvider.getEmitidoEm(token).plusSeconds(5));

        MockHttpServletRequest requisicao = filtrar(token);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(requisicao.getAttribute(MotivoRecusaSessao.ATRIBUTO)).isEqualTo(MotivoRecusaSessao.CONTA_INATIVA);
    }

    private void estado(boolean deveTrocarSenha, Instant sessoesInvalidadasEm) {
        when(usuarioRepository.buscarEstadoAcesso(EMAIL))
            .thenReturn(Optional.of(new EstadoAcessoUsuario(true, deveTrocarSenha, sessoesInvalidadasEm)));
    }

    private void estadoInativo(boolean deveTrocarSenha, Instant sessoesInvalidadasEm) {
        when(usuarioRepository.buscarEstadoAcesso(EMAIL))
            .thenReturn(Optional.of(new EstadoAcessoUsuario(false, deveTrocarSenha, sessoesInvalidadasEm)));
    }

    private String tokenAluno() {
        return jwtTokenProvider.gerarToken(EMAIL, Role.ROLE_ALUNO);
    }

    private MockHttpServletRequest filtrar(String token) throws Exception {
        MockHttpServletRequest requisicao = new MockHttpServletRequest();
        requisicao.addHeader("Authorization", "Bearer " + token);
        filtro.doFilter(requisicao, new MockHttpServletResponse(), new MockFilterChain());
        return requisicao;
    }

    private List<String> autoridadesApos(String token) throws Exception {
        filtrar(token);
        Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
        return autenticacao.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
    }
}
