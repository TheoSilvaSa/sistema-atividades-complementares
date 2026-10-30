package br.edu.tcc.atividades.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoUsuario;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.repository.LogUsuarioRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;
import br.edu.tcc.atividades.security.TokenDeTeste;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
class UsuarioSenhaIntegrationTest {

    private static final String URL = "/api/usuarios/me/senha";
    private static final String SENHA_ALUNO = "senha123";
    private static final String SENHA_COORDENADOR_ANTIGA = "abc";
    private static final String ROTA_DO_ALUNO = "/api/aluno/notificacoes/nao-lidas/contagem";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private LogUsuarioRepository logUsuarioRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${app.jwt.secret}")
    private String segredo;

    private Usuario aluno;
    private Usuario coordenador;

    @BeforeEach
    void setUp() {
        aluno = salvarUsuario("Aluno Senha", "aluno.senha@teste.com", Role.ROLE_ALUNO, "2024901", SENHA_ALUNO);
        coordenador = salvarUsuario("Coordenador Senha", "coord.senha@teste.com", Role.ROLE_COORDENADOR, null,
            SENHA_COORDENADOR_ANTIGA);
    }

    @Test
    void alterarSenha_comoAluno_deveRetornar200EGravarNovoHash() throws Exception {
        alterar(aluno, SENHA_ALUNO, "novaSenha1").andExpect(status().isOk());

        assertThat(passwordEncoder.matches("novaSenha1", hashAtual(aluno))).isTrue();
    }

    @Test
    void alterarSenha_deveDevolverTokenNovoComNoStore() throws Exception {
        alterar(aluno, SENHA_ALUNO, "novaSenha1")
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
            .andExpect(jsonPath("$.accessToken").isNotEmpty())
            .andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andExpect(jsonPath("$.expiresInMs").value(jwtTokenProvider.getExpirationMs()))
            .andExpect(jsonPath("$.trocaSenhaObrigatoria").value(false));
    }

    @Test
    void alterarSenha_tokenNovoDeveFuncionarEOAntigoDeveSerRecusadoComSessaoExpirada() throws Exception {
        String tokenAntigo = TokenDeTeste.emitidoHa(Duration.ofSeconds(5), segredo, aluno.getEmail(), aluno.getRole());

        String tokenNovo = tokenDaResposta(alterarComToken(tokenAntigo, SENHA_ALUNO, "novaSenha1")
            .andExpect(status().isOk()));

        mockMvc.perform(get(ROTA_DO_ALUNO).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAntigo))
            .andExpect(status().isUnauthorized())
            .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
            .andExpect(jsonPath("$.codigo").value("SESSAO_EXPIRADA"))
            .andExpect(jsonPath("$.detail")
                .value("Sua sessão foi encerrada porque a senha foi alterada. Faça login novamente."));
        mockMvc.perform(get(ROTA_DO_ALUNO).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenNovo))
            .andExpect(status().isOk());
    }

    @Test
    void alterarSenha_tokenEmitidoNoMesmoSegundoDaTroca_deveSerAceitoEODoSegundoAnteriorRecusado() throws Exception {
        alterar(aluno, SENHA_ALUNO, "novaSenha1").andExpect(status().isOk());
        Instant segundoDaTroca = usuarioRepository.findById(aluno.getId()).orElseThrow()
            .getSessoesInvalidadasEm().truncatedTo(ChronoUnit.SECONDS);

        String tokenDoMesmoSegundo = TokenDeTeste.emitidoEm(segundoDaTroca, segredo, aluno.getEmail(), aluno.getRole());
        String tokenDoSegundoAnterior = TokenDeTeste.emitidoEm(segundoDaTroca.minusSeconds(1), segredo,
            aluno.getEmail(), aluno.getRole());

        mockMvc.perform(get(ROTA_DO_ALUNO).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenDoMesmoSegundo))
            .andExpect(status().isOk());
        mockMvc.perform(get(ROTA_DO_ALUNO).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenDoSegundoAnterior))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.codigo").value("SESSAO_EXPIRADA"));
    }

    @Test
    void alterarSenha_comoCoordenador_deveContinuarComAcessoPeloTokenNovo() throws Exception {
        String tokenAntigo = TokenDeTeste.emitidoHa(Duration.ofSeconds(5), segredo, coordenador.getEmail(),
            coordenador.getRole());

        String tokenNovo = tokenDaResposta(alterarComToken(tokenAntigo, SENHA_COORDENADOR_ANTIGA, "novaSenha1")
            .andExpect(status().isOk()));

        mockMvc.perform(get("/api/coordenacao/dashboard").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenNovo))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/coordenacao/dashboard").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAntigo))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void alterarSenha_comSenhaAtualIncorreta_naoDeveInvalidarAsSessoes() throws Exception {
        alterar(aluno, "errada123", "novaSenha1").andExpect(status().isUnprocessableEntity());

        assertThat(usuarioRepository.findById(aluno.getId()).orElseThrow().getSessoesInvalidadasEm()).isNull();
    }

    @Test
    void alterarSenha_comTrocaObrigatoriaPendente_deveDesligarAFlag() throws Exception {
        aluno.setDeveTrocarSenha(true);
        usuarioRepository.saveAndFlush(aluno);

        alterar(aluno, SENHA_ALUNO, "novaSenha1").andExpect(status().isOk());

        assertThat(usuarioRepository.findById(aluno.getId()).orElseThrow().isDeveTrocarSenha()).isFalse();
    }

    @Test
    void alterarSenha_comSenhaAtualIncorreta_deveManterATrocaObrigatoriaPendente() throws Exception {
        aluno.setDeveTrocarSenha(true);
        usuarioRepository.saveAndFlush(aluno);

        alterar(aluno, "errada123", "novaSenha1").andExpect(status().isUnprocessableEntity());

        assertThat(usuarioRepository.findById(aluno.getId()).orElseThrow().isDeveTrocarSenha()).isTrue();
    }

    @Test
    void alterarSenha_deveRegistrarLogComAutorAlvoEIpDoXForwardedFor() throws Exception {
        alterar(aluno, SENHA_ALUNO, "novaSenha1", "203.0.113.7, 10.0.0.1").andExpect(status().isOk());

        assertThat(logUsuarioRepository.findByUsuarioAlvoIdOrderByTimestampDesc(aluno.getId()))
            .singleElement()
            .satisfies(log -> {
                assertThat(log.getAutor().getId()).isEqualTo(aluno.getId());
                assertThat(log.getUsuarioAlvo().getId()).isEqualTo(aluno.getId());
                assertThat(log.getAcao()).isEqualTo(AcaoUsuario.SENHA_ALTERADA);
                assertThat(log.getIpOrigem()).isEqualTo("203.0.113.7");
                assertThat(log.getDetalhe()).isNull();
                assertThat(log.getTimestamp()).isNotNull();
            });
    }

    @Test
    void alterarSenha_naoDeveGravarSenhaNemHashNoLog() throws Exception {
        String hashAnterior = hashAtual(aluno);

        alterar(aluno, SENHA_ALUNO, "novaSenha1").andExpect(status().isOk());

        String hashNovo = hashAtual(aluno);
        List<String> linhas = jdbcTemplate.queryForList(
            "select row_to_json(l)::text from log_usuario l where usuario_alvo_id = ?", String.class, aluno.getId());
        assertThat(linhas).singleElement().asString()
            .doesNotContain(SENHA_ALUNO, "novaSenha1", hashAnterior, hashNovo, "$2a$", "$2b$");
    }

    @Test
    void alterarSenha_comSenhaAtualIncorreta_naoDeveRegistrarLog() throws Exception {
        alterar(aluno, "errada123", "novaSenha1").andExpect(status().isUnprocessableEntity());

        assertThat(logUsuarioRepository.findByUsuarioAlvoIdOrderByTimestampDesc(aluno.getId())).isEmpty();
    }

    @Test
    void alterarSenha_comoCoordenadorComSenhaAntigaForaDoPadrao_deveRetornar200() throws Exception {
        alterar(coordenador, SENHA_COORDENADOR_ANTIGA, "novaSenha1").andExpect(status().isOk());

        assertThat(passwordEncoder.matches("novaSenha1", hashAtual(coordenador))).isTrue();
    }

    @Test
    void alterarSenha_semToken_deveRetornar401() throws Exception {
        mockMvc.perform(put(URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(corpo(SENHA_ALUNO, "novaSenha1")))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void alterarSenha_comSenhaAtualIncorreta_deveRetornar422SemAlterarHash() throws Exception {
        String hashAnterior = hashAtual(aluno);

        alterar(aluno, "errada123", "novaSenha1")
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.detail").value("Senha atual incorreta."));

        assertThat(hashAtual(aluno)).isEqualTo(hashAnterior);
    }

    @Test
    void alterarSenha_comNovaSenhaIgualAAtual_deveRetornar422() throws Exception {
        salvarHash(aluno, "senhaValida1");

        alterar(aluno, "senhaValida1", "senhaValida1")
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.detail").value("A nova senha deve ser diferente da atual."));
    }

    @Test
    void alterarSenha_comNovaSenhaSemNumeros_deveRetornar400ComErroNoCampo() throws Exception {
        alterar(aluno, SENHA_ALUNO, "somenteletras")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.novaSenha").value("Nova senha deve conter letras e números"));
    }

    @Test
    void alterarSenha_comNovaSenhaCurta_deveRetornar400ComErroNoCampo() throws Exception {
        alterar(aluno, SENHA_ALUNO, "abc123")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.novaSenha").value("Nova senha deve ter entre 8 e 72 caracteres"));
    }

    private ResultActions alterar(Usuario usuario, String senhaAtual, String novaSenha) throws Exception {
        String token = jwtTokenProvider.gerarToken(usuario.getEmail(), usuario.getRole());
        return mockMvc.perform(put(URL)
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content(corpo(senhaAtual, novaSenha)));
    }

    private ResultActions alterar(Usuario usuario, String senhaAtual, String novaSenha, String forwardedFor) throws Exception {
        String token = jwtTokenProvider.gerarToken(usuario.getEmail(), usuario.getRole());
        return mockMvc.perform(put(URL)
            .header("Authorization", "Bearer " + token)
            .header("X-Forwarded-For", forwardedFor)
            .contentType(MediaType.APPLICATION_JSON)
            .content(corpo(senhaAtual, novaSenha)));
    }

    private ResultActions alterarComToken(String token, String senhaAtual, String novaSenha) throws Exception {
        return mockMvc.perform(put(URL)
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content(corpo(senhaAtual, novaSenha)));
    }

    private String tokenDaResposta(ResultActions resultado) throws Exception {
        return objectMapper.readTree(resultado.andReturn().getResponse().getContentAsString()).get("accessToken").asText();
    }

    private String corpo(String senhaAtual, String novaSenha) {
        return """
            {"senhaAtual": "%s", "novaSenha": "%s"}
            """.formatted(senhaAtual, novaSenha);
    }

    private String hashAtual(Usuario usuario) {
        return usuarioRepository.findById(usuario.getId()).orElseThrow().getSenhaHash();
    }

    private void salvarHash(Usuario usuario, String senha) {
        usuario.setSenhaHash(passwordEncoder.encode(senha));
        usuarioRepository.saveAndFlush(usuario);
    }

    private Usuario salvarUsuario(String nome, String email, Role role, String matricula, String senha) {
        return usuarioRepository.save(Usuario.builder()
            .nome(nome)
            .email(email)
            .senhaHash(passwordEncoder.encode(senha))
            .role(role)
            .matricula(matricula)
            .build());
    }
}
