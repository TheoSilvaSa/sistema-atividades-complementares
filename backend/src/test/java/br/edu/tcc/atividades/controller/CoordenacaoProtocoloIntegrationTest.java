package br.edu.tcc.atividades.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Documento;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoAuditoria;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.domain.enums.TipoNotificacao;
import br.edu.tcc.atividades.dto.request.DecisaoAuditoriaRequest;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.CursoRepository;
import br.edu.tcc.atividades.repository.DocumentoRepository;
import br.edu.tcc.atividades.repository.LogAuditoriaRepository;
import br.edu.tcc.atividades.repository.NotificacaoRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;
import br.edu.tcc.atividades.service.S3Service;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
class CoordenacaoProtocoloIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private CursoRepository cursoRepository;

    @Autowired
    private CategoriaAtividadeRepository categoriaAtividadeRepository;

    @Autowired
    private ProtocoloRepository protocoloRepository;

    @Autowired
    private DocumentoRepository documentoRepository;

    @Autowired
    private LogAuditoriaRepository logAuditoriaRepository;

    @Autowired
    private NotificacaoRepository notificacaoRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private S3Service s3Service;

    private Protocolo protocolo;
    private CategoriaAtividade categoria;
    private String tokenCoordenador;

    @BeforeEach
    void setUp() {
        Curso curso = cursoRepository.save(Curso.builder()
            .nome("Curso Teste Protocolo")
            .cargaHorariaComplementarExigida(200)
            .build());

        categoria = categoriaAtividadeRepository.save(CategoriaAtividade.builder()
            .nome("Monitoria")
            .tetoHoras(100)
            .eixoAcademico(EixoAcademico.EXTENSAO)
            .modoCalculo(ModoCalculoCategoria.PERCENTUAL)
            .percentualAproveitamento(new BigDecimal("50.00"))
            .ativa(true)
            .build());

        Usuario aluno = usuarioRepository.save(Usuario.builder()
            .nome("Aluno Protocolo")
            .email("aluno.protocolo@teste.com")
            .senhaHash(passwordEncoder.encode("senha123"))
            .role(Role.ROLE_ALUNO)
            .matricula("2024003")
            .curso(curso)
            .build());

        Usuario coordenador = usuarioRepository.save(Usuario.builder()
            .nome("Coordenador Protocolo")
            .email("coordenador.protocolo@teste.com")
            .senhaHash(passwordEncoder.encode("senha123"))
            .role(Role.ROLE_COORDENADOR)
            .build());

        protocolo = protocoloRepository.save(Protocolo.builder()
            .aluno(aluno)
            .categoria(categoria)
            .status(StatusProtocolo.AGUARDANDO_AUDITORIA)
            .cargaHorariaDeclarada(40)
            .build());

        documentoRepository.save(Documento.builder()
            .protocolo(protocolo)
            .path("a-processar/simulado.pdf")
            .nomeArquivoOriginal("certificado.pdf")
            .contentType("application/pdf")
            .tamanhoBytes(1024L)
            .hashSha256("hash-teste-" + protocolo.getId())
            .build());

        tokenCoordenador = jwtTokenProvider.gerarToken(coordenador.getEmail(), coordenador.getRole());

        when(s3Service.extrairExtensao(any())).thenReturn("pdf");
    }

    @Test
    void triagem_deveListarProtocoloAguardandoAuditoria() throws Exception {
        // Filtra pela categoria criada neste teste (id sempre novo) para isolar o resultado de
        // protocolos pré-existentes na base — sem esse filtro, "$.content[0]" poderia apontar
        // para um registro antigo de outra massa de dados, e não para o protocolo deste teste.
        mockMvc.perform(get("/api/coordenacao/triagem")
                .param("categoriaId", categoria.getId().toString())
                .header("Authorization", "Bearer " + tokenCoordenador))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].protocoloId").value(protocolo.getId()))
            .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void triagem_deveFiltrarPorNomeDoAlunoIgnorandoCaixa() throws Exception {
        mockMvc.perform(get("/api/coordenacao/triagem")
                .param("termoBusca", "protocolo")
                .header("Authorization", "Bearer " + tokenCoordenador))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].protocoloId").value(protocolo.getId()))
            .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void triagem_deveFiltrarPorMatriculaDoAluno() throws Exception {
        mockMvc.perform(get("/api/coordenacao/triagem")
                .param("termoBusca", "2024003")
                .header("Authorization", "Bearer " + tokenCoordenador))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].protocoloId").value(protocolo.getId()));
    }

    @Test
    void triagem_naoDeveRetornarProtocoloQuandoTermoBuscaNaoCorresponde() throws Exception {
        mockMvc.perform(get("/api/coordenacao/triagem")
                .param("termoBusca", "Aluno Inexistente")
                .header("Authorization", "Bearer " + tokenCoordenador))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void splitScreen_deveRetornarPresignedUrlEDadosDoProtocolo() throws Exception {
        when(s3Service.gerarPresignedUrl(any())).thenReturn("https://bucket-teste.s3.amazonaws.com/simulado.pdf?assinatura=teste");

        mockMvc.perform(get("/api/coordenacao/protocolos/{id}/split-screen", protocolo.getId())
                .header("Authorization", "Bearer " + tokenCoordenador))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.presignedUrl").value("https://bucket-teste.s3.amazonaws.com/simulado.pdf?assinatura=teste"))
            .andExpect(jsonPath("$.alunoNome").value("Aluno Protocolo"))
            .andExpect(jsonPath("$.alunoId").value(protocolo.getAluno().getId()));
    }

    @Test
    void decisao_aprovar_deveAtualizarStatusERegistrarAuditoriaSemMoverArquivoAntesDoCommit() throws Exception {
        DecisaoAuditoriaRequest request = new DecisaoAuditoriaRequest(AcaoAuditoria.APROVAR, null, null, "Certificado válido");

        mockMvc.perform(post("/api/coordenacao/protocolos/{id}/decisao", protocolo.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request))
                .header("Authorization", "Bearer " + tokenCoordenador))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("APROVADO"));

        assertThat(logAuditoriaRepository.findByProtocoloIdOrderByTimestampDesc(protocolo.getId())).hasSize(1);
        assertThat(documentoRepository.findByProtocoloId(protocolo.getId())).get()
            .extracting(Documento::getPath).isEqualTo("a-processar/simulado.pdf");
        verify(s3Service, never()).copiarParaProcessados(any(), any(), any(), any(), any());
    }

    @Test
    void decisao_rejeitarSemJustificativa_deveRetornar422() throws Exception {
        DecisaoAuditoriaRequest request = new DecisaoAuditoriaRequest(AcaoAuditoria.REJEITAR, null, null, null);

        mockMvc.perform(post("/api/coordenacao/protocolos/{id}/decisao", protocolo.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request))
                .header("Authorization", "Bearer " + tokenCoordenador))
            .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void decisao_rejeitarComJustificativa_deveAtualizarStatusParaRejeitado() throws Exception {
        DecisaoAuditoriaRequest request = new DecisaoAuditoriaRequest(AcaoAuditoria.REJEITAR, null, null, "Documento ilegível");

        mockMvc.perform(post("/api/coordenacao/protocolos/{id}/decisao", protocolo.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request))
                .header("Authorization", "Bearer " + tokenCoordenador))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("REJEITADO"));
    }

    @Test
    void decisao_cancelar_naoDeveAlterarStatusNemMoverArquivo() throws Exception {
        DecisaoAuditoriaRequest request = new DecisaoAuditoriaRequest(AcaoAuditoria.CANCELAR, null, null, null);

        mockMvc.perform(post("/api/coordenacao/protocolos/{id}/decisao", protocolo.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request))
                .header("Authorization", "Bearer " + tokenCoordenador))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("AGUARDANDO_AUDITORIA"));

        verify(s3Service, never()).copiarParaProcessados(any(), any(), any(), any(), any());
    }

    @Test
    void decisao_aprovar_deveNotificarAlunoComHorasAproveitadas() throws Exception {
        DecisaoAuditoriaRequest request = new DecisaoAuditoriaRequest(AcaoAuditoria.APROVAR, null, null, null);

        mockMvc.perform(post("/api/coordenacao/protocolos/{id}/decisao", protocolo.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request))
                .header("Authorization", "Bearer " + tokenCoordenador))
            .andExpect(status().isOk());

        assertThat(notificacaoRepository.findByProtocoloId(protocolo.getId())).singleElement().satisfies(notificacao -> {
            assertThat(notificacao.getTipo()).isEqualTo(TipoNotificacao.APROVADO);
            assertThat(notificacao.getTitulo()).isEqualTo("Certificado aprovado");
            assertThat(notificacao.getUsuario().getId()).isEqualTo(protocolo.getAluno().getId());
            assertThat(notificacao.getMensagem())
                .isEqualTo("Seu certificado da categoria Monitoria foi aprovado com 20 h aproveitadas.");
        });
    }

    @Test
    void decisao_aprovarComZeroHoras_deveNotificarComoRegistroUsandoStatusDoMotor() throws Exception {
        DecisaoAuditoriaRequest request = new DecisaoAuditoriaRequest(AcaoAuditoria.APROVAR, null, 1, null);

        mockMvc.perform(post("/api/coordenacao/protocolos/{id}/decisao", protocolo.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request))
                .header("Authorization", "Bearer " + tokenCoordenador))
            .andExpect(status().isOk());

        assertThat(notificacaoRepository.findByProtocoloId(protocolo.getId())).singleElement().satisfies(notificacao -> {
            assertThat(notificacao.getTitulo()).isEqualTo("Certificado registrado");
            assertThat(notificacao.getMensagem()).isEqualTo("Seu certificado da categoria Monitoria foi registrado, "
                + "mas a carga horária aproveitável ficou abaixo de 1 hora e frações de hora não são computadas.");
        });
    }

    @Test
    void decisao_rejeitar_deveNotificarAlunoComJustificativa() throws Exception {
        DecisaoAuditoriaRequest request = new DecisaoAuditoriaRequest(AcaoAuditoria.REJEITAR, null, null, "Documento ilegível");

        mockMvc.perform(post("/api/coordenacao/protocolos/{id}/decisao", protocolo.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request))
                .header("Authorization", "Bearer " + tokenCoordenador))
            .andExpect(status().isOk());

        assertThat(notificacaoRepository.findByProtocoloId(protocolo.getId())).singleElement().satisfies(notificacao -> {
            assertThat(notificacao.getTipo()).isEqualTo(TipoNotificacao.REJEITADO);
            assertThat(notificacao.getMensagem()).endsWith("Justificativa: Documento ilegível");
        });
    }

    @Test
    void decisao_cancelar_naoDeveNotificarAluno() throws Exception {
        DecisaoAuditoriaRequest request = new DecisaoAuditoriaRequest(AcaoAuditoria.CANCELAR, null, null, null);

        mockMvc.perform(post("/api/coordenacao/protocolos/{id}/decisao", protocolo.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request))
                .header("Authorization", "Bearer " + tokenCoordenador))
            .andExpect(status().isOk());

        assertThat(notificacaoRepository.findByProtocoloId(protocolo.getId())).isEmpty();
    }
}
