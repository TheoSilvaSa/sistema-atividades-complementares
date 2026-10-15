package br.edu.tcc.atividades.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.MotivoRevisao;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.domain.enums.TipoNotificacao;
import br.edu.tcc.atividades.dto.request.UploadCertificadoRequest;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.CursoRepository;
import br.edu.tcc.atividades.repository.NotificacaoRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;
import br.edu.tcc.atividades.service.S3Service;
import br.edu.tcc.atividades.service.TextractExtractionResult;
import br.edu.tcc.atividades.service.TextractService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
class CertificadoIntegrationTest {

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
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private S3Service s3Service;

    @MockitoBean
    private TextractService textractService;

    @Autowired
    private ProtocoloRepository protocoloRepository;

    @Autowired
    private NotificacaoRepository notificacaoRepository;

    private CategoriaAtividade categoria;
    private Usuario aluno;
    private String tokenAluno;

    @BeforeEach
    void setUp() {
        Curso curso = cursoRepository.save(Curso.builder()
            .nome("Curso Teste Certificado")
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

        aluno = usuarioRepository.save(Usuario.builder()
            .nome("Aluno Certificado")
            .email("aluno.cert@teste.com")
            .senhaHash(passwordEncoder.encode("senha123"))
            .role(Role.ROLE_ALUNO)
            .matricula("2024002")
            .curso(curso)
            .build());

        tokenAluno = jwtTokenProvider.gerarToken(aluno.getEmail(), aluno.getRole());

        when(s3Service.calcularHashSha256(any())).thenReturn("hash-simulado-" + UUID.randomUUID());
        when(s3Service.uploadParaProcessar(any(), any(), any())).thenReturn("a-processar/simulado.pdf");
    }

    @Test
    void upload_deveCriarProtocoloAguardandoAuditoriaQuandoOcrOk() throws Exception {
        when(textractService.analisarDocumento(any(), any(), any())).thenReturn(
            new TextractExtractionResult("Aluno Teste", new BigDecimal("95.00"), 40, new BigDecimal("95.00"),
                LocalDate.now(), new BigDecimal("95.00"), new BigDecimal("95.00"), null));

        mockMvc.perform(multipart("/api/aluno/certificados")
                .file(arquivoTeste())
                .file(dadosTeste(categoria.getId()))
                .header("Authorization", "Bearer " + tokenAluno))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("AGUARDANDO_AUDITORIA"))
            .andExpect(jsonPath("$.cargaHorariaDeclarada").value(40));
    }

    @Test
    void upload_deveCriarProtocoloRevisaoNecessariaQuandoTextractIndisponivel() throws Exception {
        when(textractService.analisarDocumento(any(), any(), any())).thenReturn(TextractExtractionResult.indisponivel());

        mockMvc.perform(multipart("/api/aluno/certificados")
                .file(arquivoTeste())
                .file(dadosTeste(categoria.getId()))
                .header("Authorization", "Bearer " + tokenAluno))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("REVISAO_NECESSARIA"))
            .andExpect(jsonPath("$.motivoRevisao").value("TEXTRACT_INDISPONIVEL"));
    }

    @Test
    void upload_emRevisaoNecessaria_deveNotificarAluno() throws Exception {
        when(textractService.analisarDocumento(any(), any(), any())).thenReturn(TextractExtractionResult.indisponivel());

        mockMvc.perform(multipart("/api/aluno/certificados")
                .file(arquivoTeste())
                .file(dadosTeste(categoria.getId()))
                .header("Authorization", "Bearer " + tokenAluno))
            .andExpect(status().isCreated());

        Protocolo protocolo = protocoloRepository.findByAlunoIdOrderByDataEnvioDesc(aluno.getId()).get(0);
        assertThat(notificacaoRepository.findByProtocoloId(protocolo.getId())).singleElement().satisfies(notificacao -> {
            assertThat(notificacao.getTipo()).isEqualTo(TipoNotificacao.REVISAO_NECESSARIA);
            assertThat(notificacao.getUsuario().getId()).isEqualTo(aluno.getId());
            assertThat(notificacao.isLida()).isFalse();
        });
    }

    @Test
    void upload_aguardandoAuditoria_naoDeveNotificarAluno() throws Exception {
        when(textractService.analisarDocumento(any(), any(), any())).thenReturn(
            new TextractExtractionResult("Aluno Teste", new BigDecimal("95.00"), 40, new BigDecimal("95.00"),
                LocalDate.now(), new BigDecimal("95.00"), new BigDecimal("95.00"), null));

        mockMvc.perform(multipart("/api/aluno/certificados")
                .file(arquivoTeste())
                .file(dadosTeste(categoria.getId()))
                .header("Authorization", "Bearer " + tokenAluno))
            .andExpect(status().isCreated());

        Protocolo protocolo = protocoloRepository.findByAlunoIdOrderByDataEnvioDesc(aluno.getId()).get(0);
        assertThat(notificacaoRepository.findByProtocoloId(protocolo.getId())).isEmpty();
    }

    @Test
    void upload_deveRetornar409QuandoHashJaExisteParaOutroDocumento() throws Exception {
        when(s3Service.calcularHashSha256(any())).thenReturn("hash-duplicado-fixo");
        when(textractService.analisarDocumento(any(), any(), any())).thenReturn(
            new TextractExtractionResult("Aluno Teste", new BigDecimal("95.00"), 40, new BigDecimal("95.00"),
                LocalDate.now(), new BigDecimal("95.00"), new BigDecimal("95.00"), null));

        mockMvc.perform(multipart("/api/aluno/certificados")
                .file(arquivoTeste())
                .file(dadosTeste(categoria.getId()))
                .header("Authorization", "Bearer " + tokenAluno))
            .andExpect(status().isCreated());

        mockMvc.perform(multipart("/api/aluno/certificados")
                .file(arquivoTeste())
                .file(dadosTeste(categoria.getId()))
                .header("Authorization", "Bearer " + tokenAluno))
            .andExpect(status().isConflict());
    }

    @Test
    void upload_deveRetornar422ParaCategoriaInativa() throws Exception {
        CategoriaAtividade categoriaInativa = categoriaAtividadeRepository.save(CategoriaAtividade.builder()
            .nome("Categoria Inativa")
            .tetoHoras(50)
            .eixoAcademico(EixoAcademico.EXTENSAO)
            .modoCalculo(ModoCalculoCategoria.PERCENTUAL)
            .percentualAproveitamento(new BigDecimal("30.00"))
            .ativa(false)
            .build());

        mockMvc.perform(multipart("/api/aluno/certificados")
                .file(arquivoTeste())
                .file(dadosTeste(categoriaInativa.getId()))
                .header("Authorization", "Bearer " + tokenAluno))
            .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void upload_deveRetornar422ParaFormatoNaoSuportado() throws Exception {
        MockMultipartFile arquivoInvalido = new MockMultipartFile(
            "arquivo", "planilha.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "conteudo".getBytes());

        mockMvc.perform(multipart("/api/aluno/certificados")
                .file(arquivoInvalido)
                .file(dadosTeste(categoria.getId()))
                .header("Authorization", "Bearer " + tokenAluno))
            .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void listarCertificados_deveRetornarHistoricoDoAluno() throws Exception {
        mockMvc.perform(get("/api/aluno/certificados").header("Authorization", "Bearer " + tokenAluno))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isArray());
    }

    @Test
    void dashboard_deveRetornarProgressoDoAluno() throws Exception {
        protocoloRepository.save(Protocolo.builder()
            .aluno(aluno)
            .categoria(categoria)
            .status(StatusProtocolo.APROVADO)
            .cargaHorariaAproveitada(new BigDecimal("40.00"))
            .build());
        protocoloRepository.save(Protocolo.builder()
            .aluno(aluno)
            .categoria(categoria)
            .status(StatusProtocolo.REVISAO_NECESSARIA)
            .motivoRevisao(MotivoRevisao.BAIXA_CONFIANCA_OCR)
            .build());

        mockMvc.perform(get("/api/aluno/dashboard").header("Authorization", "Bearer " + tokenAluno))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.cargaHorariaComplementarExigida").value(200))
            .andExpect(jsonPath("$.totalHorasAproveitadas").value(40))
            .andExpect(jsonPath("$.percentualConcluido").value(20))
            .andExpect(jsonPath("$.situacao").value("PENDENTE"))
            .andExpect(jsonPath("$.horasPorEixo.length()").value(3))
            .andExpect(jsonPath("$.horasPorEixo[2].eixo").value("EXTENSAO"))
            .andExpect(jsonPath("$.horasPorEixo[2].horasAproveitadas").value(40))
            .andExpect(jsonPath("$.distribuicaoPorCategoria").doesNotExist())
            .andExpect(jsonPath("$.categorias[?(@.nome == 'Monitoria')].horasAproveitadas").value(40))
            .andExpect(jsonPath("$.categorias[?(@.nome == 'Monitoria')].horasRestantes").value(60))
            .andExpect(jsonPath("$.categorias[?(@.nome == 'Monitoria')].emAnalise").value(1))
            .andExpect(jsonPath("$.categorias[?(@.nome == 'Monitoria')].limiteAtingido").value(false))
            .andExpect(jsonPath("$.categorias[?(@.nome == 'Monitoria')].motivoRevisao").doesNotExist());
    }

    private MockMultipartFile arquivoTeste() {
        return new MockMultipartFile("arquivo", "certificado.pdf", "application/pdf", "conteudo-certificado".getBytes());
    }

    private MockMultipartFile dadosTeste(Long categoriaId) throws Exception {
        return new MockMultipartFile("dados", "", "application/json",
            objectMapper.writeValueAsBytes(new UploadCertificadoRequest(categoriaId)));
    }
}
