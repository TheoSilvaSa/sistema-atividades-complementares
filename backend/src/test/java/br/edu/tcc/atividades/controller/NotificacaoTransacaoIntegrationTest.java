package br.edu.tcc.atividades.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.IllegalTransactionStateException;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Documento;
import br.edu.tcc.atividades.domain.entity.Notificacao;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoAuditoria;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.dto.request.DecisaoAuditoriaRequest;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.CursoRepository;
import br.edu.tcc.atividades.repository.DocumentoRepository;
import br.edu.tcc.atividades.repository.LogAuditoriaRepository;
import br.edu.tcc.atividades.repository.NotificacaoRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;
import br.edu.tcc.atividades.service.NotificacaoService;
import br.edu.tcc.atividades.service.S3Service;

/**
 * Sem @Transactional na classe: cada repositório confirma sua própria transação, o que permite
 * verificar o rollback real de decidir(). Os dados criados são removidos em @AfterEach.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
class NotificacaoTransacaoIntegrationTest {

    private static final String PATH_A_PROCESSAR = "a-processar/transacao.pdf";
    private static final String PATH_PROCESSADO = "processados/transacao.pdf";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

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
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private NotificacaoService notificacaoService;

    @MockitoBean
    private NotificacaoRepository notificacaoRepository;

    @MockitoBean
    private S3Service s3Service;

    private Curso curso;
    private CategoriaAtividade categoria;
    private Usuario aluno;
    private Usuario coordenador;
    private Protocolo protocolo;
    private Documento documento;
    private String tokenCoordenador;

    @BeforeEach
    void setUp() {
        String sufixo = UUID.randomUUID().toString().substring(0, 8);

        curso = cursoRepository.save(Curso.builder()
            .nome("Curso Transação " + sufixo)
            .cargaHorariaComplementarExigida(200)
            .build());

        categoria = categoriaAtividadeRepository.save(CategoriaAtividade.builder()
            .nome("Categoria Transação " + sufixo)
            .tetoHoras(100)
            .eixoAcademico(EixoAcademico.EXTENSAO)
            .modoCalculo(ModoCalculoCategoria.PERCENTUAL)
            .percentualAproveitamento(new BigDecimal("50.00"))
            .ativa(true)
            .build());

        aluno = usuarioRepository.save(Usuario.builder()
            .nome("Aluno Transação")
            .email("aluno.transacao." + sufixo + "@teste.com")
            .senhaHash("hash-irrelevante")
            .role(Role.ROLE_ALUNO)
            .matricula("TX" + sufixo)
            .curso(curso)
            .build());

        coordenador = usuarioRepository.save(Usuario.builder()
            .nome("Coordenador Transação")
            .email("coord.transacao." + sufixo + "@teste.com")
            .senhaHash("hash-irrelevante")
            .role(Role.ROLE_COORDENADOR)
            .build());

        protocolo = protocoloRepository.save(Protocolo.builder()
            .aluno(aluno)
            .categoria(categoria)
            .status(StatusProtocolo.AGUARDANDO_AUDITORIA)
            .cargaHorariaDeclarada(40)
            .build());

        documento = documentoRepository.save(Documento.builder()
            .protocolo(protocolo)
            .path(PATH_A_PROCESSAR)
            .nomeArquivoOriginal("certificado.pdf")
            .contentType("application/pdf")
            .tamanhoBytes(1024L)
            .hashSha256("hash-transacao-" + sufixo)
            .build());

        tokenCoordenador = jwtTokenProvider.gerarToken(coordenador.getEmail(), coordenador.getRole());

        when(s3Service.extrairExtensao(any())).thenReturn("pdf");
        when(s3Service.copiarParaProcessados(any(), any(), any(), any(), any())).thenReturn(PATH_PROCESSADO);
    }

    @AfterEach
    void limparDados() {
        if (protocolo != null) {
            jdbcTemplate.update("delete from notificacao where protocolo_id = ?", protocolo.getId());
            jdbcTemplate.update("delete from log_auditoria where protocolo_id = ?", protocolo.getId());
            jdbcTemplate.update("delete from documento where protocolo_id = ?", protocolo.getId());
            jdbcTemplate.update("delete from protocolo where id = ?", protocolo.getId());
        }
        if (aluno != null) {
            jdbcTemplate.update("delete from usuario where id = ?", aluno.getId());
        }
        if (coordenador != null) {
            jdbcTemplate.update("delete from usuario where id = ?", coordenador.getId());
        }
        if (categoria != null) {
            jdbcTemplate.update("delete from categoria_atividade where id = ?", categoria.getId());
        }
        if (curso != null) {
            jdbcTemplate.update("delete from curso where id = ?", curso.getId());
        }
    }

    @Test
    void notificar_foraDeTransacao_deveSerRecusado() {
        assertThatThrownBy(() -> notificacaoService.notificarRevisaoNecessaria(protocolo))
            .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void decidir_quandoGravacaoDaNotificacaoFalha_deveDesfazerMudancaDeStatusEAuditoria() throws Exception {
        when(notificacaoRepository.save(any(Notificacao.class))).thenThrow(new IllegalStateException("Falha simulada"));
        DecisaoAuditoriaRequest request = new DecisaoAuditoriaRequest(AcaoAuditoria.APROVAR, null, null, null);

        mockMvc.perform(post("/api/coordenacao/protocolos/{id}/decisao", protocolo.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request))
                .header("Authorization", "Bearer " + tokenCoordenador))
            .andExpect(status().isInternalServerError());

        Protocolo recarregado = protocoloRepository.findById(protocolo.getId()).orElseThrow();
        assertThat(recarregado.getStatus()).isEqualTo(StatusProtocolo.AGUARDANDO_AUDITORIA);
        assertThat(recarregado.getCargaHorariaAproveitada()).isNull();
        assertThat(logAuditoriaRepository.findByProtocoloIdOrderByTimestampDesc(protocolo.getId())).isEmpty();
        assertThat(pathDoDocumento()).isEqualTo(PATH_A_PROCESSAR);
        verify(s3Service, never()).copiarParaProcessados(any(), any(), any(), any(), any());
        verify(s3Service, never()).excluir(any());
    }

    @Test
    void decidir_aprovar_deveMoverArquivoDepoisDoCommitNaOrdemCopiaPathExclusao() throws Exception {
        AtomicReference<String> pathNoMomentoDaExclusao = new AtomicReference<>();
        doAnswer(invocacao -> {
            pathNoMomentoDaExclusao.set(pathDoDocumento());
            return null;
        }).when(s3Service).excluir(PATH_A_PROCESSAR);

        decidir(AcaoAuditoria.APROVAR, null).andExpect(status().isOk());

        assertThat(protocoloRepository.findById(protocolo.getId()).orElseThrow().getStatus())
            .isEqualTo(StatusProtocolo.APROVADO);
        assertThat(pathDoDocumento()).isEqualTo(PATH_PROCESSADO);
        assertThat(pathNoMomentoDaExclusao).hasValue(PATH_PROCESSADO);
        InOrder ordem = inOrder(s3Service);
        ordem.verify(s3Service).copiarParaProcessados(
            PATH_A_PROCESSAR, aluno.getId(), protocolo.getId(), documento.getHashSha256(), "pdf");
        ordem.verify(s3Service).excluir(PATH_A_PROCESSAR);
    }

    @Test
    void decidir_quandoCopiaNoS3FalhaDepoisDoCommit_deveManterDecisaoEDocumentoNoPathAntigo() throws Exception {
        when(s3Service.copiarParaProcessados(any(), any(), any(), any(), any()))
            .thenThrow(new IllegalStateException("S3 indisponível"));

        decidir(AcaoAuditoria.REJEITAR, "Documento ilegível").andExpect(status().isOk());

        assertThat(protocoloRepository.findById(protocolo.getId()).orElseThrow().getStatus())
            .isEqualTo(StatusProtocolo.REJEITADO);
        assertThat(logAuditoriaRepository.findByProtocoloIdOrderByTimestampDesc(protocolo.getId())).hasSize(1);
        assertThat(pathDoDocumento()).isEqualTo(PATH_A_PROCESSAR);
        verify(s3Service, never()).excluir(any());
    }

    private ResultActions decidir(AcaoAuditoria acao, String justificativa) throws Exception {
        DecisaoAuditoriaRequest request = new DecisaoAuditoriaRequest(acao, null, null, justificativa);
        return mockMvc.perform(post("/api/coordenacao/protocolos/{id}/decisao", protocolo.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request))
            .header("Authorization", "Bearer " + tokenCoordenador));
    }

    private String pathDoDocumento() {
        return jdbcTemplate.queryForObject("select path from documento where id = ?", String.class, documento.getId());
    }
}
