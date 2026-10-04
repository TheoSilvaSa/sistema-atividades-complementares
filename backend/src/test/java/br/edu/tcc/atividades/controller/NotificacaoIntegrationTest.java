package br.edu.tcc.atividades.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Notificacao;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.domain.enums.TipoNotificacao;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.CursoRepository;
import br.edu.tcc.atividades.repository.NotificacaoRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;
import jakarta.persistence.EntityManager;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
class NotificacaoIntegrationTest {

    private static final String URL = "/api/aluno/notificacoes";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private CursoRepository cursoRepository;

    @Autowired
    private CategoriaAtividadeRepository categoriaAtividadeRepository;

    @Autowired
    private ProtocoloRepository protocoloRepository;

    @Autowired
    private NotificacaoRepository notificacaoRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private EntityManager entityManager;

    private String tokenAluno;
    private String tokenCoordenador;
    private Notificacao notificacaoAntiga;
    private Notificacao notificacaoRecente;
    private Notificacao notificacaoDeOutroAluno;

    @BeforeEach
    void setUp() {
        Curso curso = cursoRepository.save(Curso.builder()
            .nome("Curso Teste Notificação")
            .cargaHorariaComplementarExigida(200)
            .build());

        CategoriaAtividade categoria = categoriaAtividadeRepository.save(CategoriaAtividade.builder()
            .nome("Categoria Teste Notificação")
            .tetoHoras(100)
            .eixoAcademico(EixoAcademico.EXTENSAO)
            .modoCalculo(ModoCalculoCategoria.PERCENTUAL)
            .percentualAproveitamento(new BigDecimal("50.00"))
            .ativa(true)
            .build());

        Usuario aluno = salvarUsuario("Aluno Notificação", "aluno.notif@teste.com", Role.ROLE_ALUNO, "2024101", curso);
        Usuario outroAluno = salvarUsuario("Outro Aluno Notificação", "outro.notif@teste.com", Role.ROLE_ALUNO, "2024102", curso);
        Usuario coordenador = salvarUsuario("Coordenador Notificação", "coord.notif@teste.com", Role.ROLE_COORDENADOR, null, null);

        Protocolo protocoloAluno = salvarProtocolo(aluno, categoria);
        Protocolo protocoloAlunoAprovado = salvarProtocolo(aluno, categoria);
        Protocolo protocoloOutroAluno = salvarProtocolo(outroAluno, categoria);

        notificacaoAntiga = salvarNotificacao(aluno, protocoloAluno, TipoNotificacao.REVISAO_NECESSARIA);
        notificacaoRecente = salvarNotificacao(aluno, protocoloAlunoAprovado, TipoNotificacao.APROVADO);
        notificacaoDeOutroAluno = salvarNotificacao(outroAluno, protocoloOutroAluno, TipoNotificacao.REJEITADO);

        tokenAluno = jwtTokenProvider.gerarToken(aluno.getEmail(), aluno.getRole());
        tokenCoordenador = jwtTokenProvider.gerarToken(coordenador.getEmail(), coordenador.getRole());
    }

    @Test
    void listar_semToken_deveRetornar401() throws Exception {
        mockMvc.perform(get(URL))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void listar_comTokenDeCoordenador_deveRetornar403() throws Exception {
        mockMvc.perform(get(URL).header("Authorization", "Bearer " + tokenCoordenador))
            .andExpect(status().isForbidden());
    }

    @Test
    void listar_deveRetornarApenasNotificacoesDoAlunoDaMaisRecenteParaAMaisAntiga() throws Exception {
        mockMvc.perform(get(URL).header("Authorization", "Bearer " + tokenAluno))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].id").value(notificacaoRecente.getId()))
            .andExpect(jsonPath("$[0].tipo").value("APROVADO"))
            .andExpect(jsonPath("$[0].lida").value(false))
            .andExpect(jsonPath("$[1].id").value(notificacaoAntiga.getId()));
    }

    @Test
    void listar_deveRespeitarLimiteInformado() throws Exception {
        mockMvc.perform(get(URL).param("limite", "1").header("Authorization", "Bearer " + tokenAluno))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].id").value(notificacaoRecente.getId()));
    }

    @Test
    void listar_comLimiteForaDoIntervalo_deveRetornar400() throws Exception {
        mockMvc.perform(get(URL).param("limite", "0").header("Authorization", "Bearer " + tokenAluno))
            .andExpect(status().isBadRequest());
        mockMvc.perform(get(URL).param("limite", "51").header("Authorization", "Bearer " + tokenAluno))
            .andExpect(status().isBadRequest());
    }

    @Test
    void contarNaoLidas_deveContarApenasNotificacoesDoAluno() throws Exception {
        mockMvc.perform(get(URL + "/nao-lidas/contagem").header("Authorization", "Bearer " + tokenAluno))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.naoLidas").value(2));
    }

    @Test
    void marcarComoLida_deveRetornar204EMarcarNotificacaoDoAluno() throws Exception {
        mockMvc.perform(patch(URL + "/{id}/lida", notificacaoRecente.getId()).header("Authorization", "Bearer " + tokenAluno))
            .andExpect(status().isNoContent());

        Notificacao atualizada = recarregar(notificacaoRecente);
        assertThat(atualizada.isLida()).isTrue();
        assertThat(atualizada.getDataLeitura()).isNotNull();

        mockMvc.perform(get(URL + "/nao-lidas/contagem").header("Authorization", "Bearer " + tokenAluno))
            .andExpect(jsonPath("$.naoLidas").value(1));
    }

    @Test
    void marcarComoLida_notificacaoDeOutroAluno_deveRetornar404EContinuarNaoLida() throws Exception {
        mockMvc.perform(patch(URL + "/{id}/lida", notificacaoDeOutroAluno.getId()).header("Authorization", "Bearer " + tokenAluno))
            .andExpect(status().isNotFound());

        assertThat(recarregar(notificacaoDeOutroAluno).isLida()).isFalse();
    }

    @Test
    void marcarTodasComoLidas_naoDeveAfetarNotificacoesDeOutroAluno() throws Exception {
        mockMvc.perform(patch(URL + "/lidas").header("Authorization", "Bearer " + tokenAluno))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.atualizadas").value(2));

        assertThat(recarregar(notificacaoAntiga).isLida()).isTrue();
        assertThat(recarregar(notificacaoRecente).isLida()).isTrue();
        assertThat(recarregar(notificacaoDeOutroAluno).isLida()).isFalse();
    }

    private Usuario salvarUsuario(String nome, String email, Role role, String matricula, Curso curso) {
        return usuarioRepository.save(Usuario.builder()
            .nome(nome)
            .email(email)
            .senhaHash(passwordEncoder.encode("senha123"))
            .role(role)
            .matricula(matricula)
            .curso(curso)
            .build());
    }

    private Protocolo salvarProtocolo(Usuario aluno, CategoriaAtividade categoria) {
        return protocoloRepository.save(Protocolo.builder()
            .aluno(aluno)
            .categoria(categoria)
            .status(StatusProtocolo.AGUARDANDO_AUDITORIA)
            .cargaHorariaDeclarada(40)
            .build());
    }

    private Notificacao salvarNotificacao(Usuario aluno, Protocolo protocolo, TipoNotificacao tipo) {
        return notificacaoRepository.saveAndFlush(Notificacao.builder()
            .usuario(aluno)
            .protocolo(protocolo)
            .tipo(tipo)
            .titulo("Título " + tipo)
            .mensagem("Mensagem " + tipo)
            .build());
    }

    private Notificacao recarregar(Notificacao notificacao) {
        entityManager.flush();
        entityManager.clear();
        return notificacaoRepository.findById(notificacao.getId()).orElseThrow();
    }
}
