package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Documento;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.MotivoRevisao;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.dto.response.DocumentoResponse;
import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.DocumentoRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;

class CertificadoServiceTest {

    private UsuarioRepository usuarioRepository;
    private CategoriaAtividadeRepository categoriaAtividadeRepository;
    private ProtocoloRepository protocoloRepository;
    private DocumentoRepository documentoRepository;
    private S3Service s3Service;
    private ImagemPreProcessamentoService imagemPreProcessamentoService;
    private TextractService textractService;
    private NotificacaoService notificacaoService;
    private CertificadoService certificadoService;

    @BeforeEach
    void setUp() {
        usuarioRepository = mock(UsuarioRepository.class);
        categoriaAtividadeRepository = mock(CategoriaAtividadeRepository.class);
        protocoloRepository = mock(ProtocoloRepository.class);
        documentoRepository = mock(DocumentoRepository.class);
        s3Service = mock(S3Service.class);
        imagemPreProcessamentoService = mock(ImagemPreProcessamentoService.class);
        textractService = mock(TextractService.class);
        notificacaoService = mock(NotificacaoService.class);

        certificadoService = new CertificadoService(
            usuarioRepository, categoriaAtividadeRepository, protocoloRepository,
            documentoRepository, s3Service, imagemPreProcessamentoService, textractService, notificacaoService);
    }

    @Test
    void submeter_deveNotificarAlunoQuandoProtocoloCaiEmRevisaoNecessaria() {
        CategoriaAtividade categoria = categoriaHorasFixas(5L, "Trabalho voluntário e doação de sangue", new BigDecimal("5.00"));
        prepararSubmissaoBasica(categoria);
        when(textractService.analisarDocumento(any(), any(), any())).thenReturn(TextractExtractionResult.indisponivel());

        certificadoService.submeter("aluno@teste.com", 5L, arquivoTeste());

        Protocolo protocoloSalvo = capturarProtocoloSalvo();
        verify(notificacaoService).notificarRevisaoNecessaria(protocoloSalvo);
    }

    @Test
    void submeter_naoDeveNotificarAlunoQuandoProtocoloVaiDiretoParaAuditoria() {
        CategoriaAtividade categoria = categoriaHorasFixas(5L, "Trabalho voluntário e doação de sangue", new BigDecimal("5.00"));
        prepararSubmissaoBasica(categoria);
        when(textractService.analisarDocumento(any(), any(), any())).thenReturn(new TextractExtractionResult(
            "Aluno Teste", new BigDecimal("95.00"), 5, new BigDecimal("95.00"),
            null, null, new BigDecimal("95.00"), null));

        certificadoService.submeter("aluno@teste.com", 5L, arquivoTeste());

        verifyNoInteractions(notificacaoService);
    }

    @Test
    void submeter_naoDeveNotificarAlunoQuandoCargaTabeladaResolveAusenciaDeCargaHoraria() {
        CategoriaAtividade categoria = categoriaHorasFixas(5L, "Trabalho voluntário e doação de sangue", new BigDecimal("5.00"));
        prepararSubmissaoBasica(categoria);
        when(textractService.analisarDocumento(any(), any(), any())).thenReturn(new TextractExtractionResult(
            "Aluno Teste", new BigDecimal("95.00"), null, null,
            null, null, new BigDecimal("90.00"), MotivoRevisao.CARGA_HORARIA_NAO_IDENTIFICADA));

        certificadoService.submeter("aluno@teste.com", 5L, arquivoTeste());

        verifyNoInteractions(notificacaoService);
    }

    @Test
    void obterDocumento_deveRetornarUrlAssinadaQuandoProtocoloPertenceAoAluno() {
        Usuario aluno = Usuario.builder().id(1L).nome("Aluno Teste").email("aluno@teste.com").role(Role.ROLE_ALUNO).build();
        Protocolo protocolo = Protocolo.builder().id(10L).aluno(aluno).build();
        Documento documento = Documento.builder().protocolo(protocolo).path("processados/2026/1/10_hash.pdf").build();

        when(usuarioRepository.findByEmail("aluno@teste.com")).thenReturn(Optional.of(aluno));
        when(protocoloRepository.findById(10L)).thenReturn(Optional.of(protocolo));
        when(documentoRepository.findByProtocoloId(10L)).thenReturn(Optional.of(documento));
        when(s3Service.gerarPresignedUrl("processados/2026/1/10_hash.pdf")).thenReturn("https://bucket-teste.s3.amazonaws.com/url-assinada");

        DocumentoResponse resultado = certificadoService.obterDocumento(10L, "aluno@teste.com");

        assertThat(resultado.presignedUrl()).isEqualTo("https://bucket-teste.s3.amazonaws.com/url-assinada");
    }

    @Test
    void obterDocumento_deveLancarNaoEncontradoQuandoProtocoloPertenceAOutroAluno() {
        Usuario alunoAutenticado = Usuario.builder().id(1L).nome("Aluno A").email("alunoA@teste.com").role(Role.ROLE_ALUNO).build();
        Usuario outroAluno = Usuario.builder().id(2L).nome("Aluno B").email("alunoB@teste.com").role(Role.ROLE_ALUNO).build();
        Protocolo protocoloDeOutroAluno = Protocolo.builder().id(20L).aluno(outroAluno).build();

        when(usuarioRepository.findByEmail("alunoA@teste.com")).thenReturn(Optional.of(alunoAutenticado));
        when(protocoloRepository.findById(20L)).thenReturn(Optional.of(protocoloDeOutroAluno));

        assertThatThrownBy(() -> certificadoService.obterDocumento(20L, "alunoA@teste.com"))
            .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void obterDocumento_deveLancarNaoEncontradoQuandoProtocoloNaoExiste() {
        Usuario aluno = Usuario.builder().id(1L).nome("Aluno Teste").email("aluno@teste.com").role(Role.ROLE_ALUNO).build();
        when(usuarioRepository.findByEmail("aluno@teste.com")).thenReturn(Optional.of(aluno));
        when(protocoloRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> certificadoService.obterDocumento(999L, "aluno@teste.com"))
            .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void submeter_deveAtribuirCargaHorariaTabeladaEAnularMotivoQuandoCategoriaEhHorasFixasSemCargaDetectada() {
        CategoriaAtividade categoria = categoriaHorasFixas(5L, "Trabalho voluntário e doação de sangue", new BigDecimal("5.00"));
        prepararSubmissaoBasica(categoria);

        TextractExtractionResult resultadoOcr = new TextractExtractionResult(
            "Aluno Teste", new BigDecimal("95.00"), null, null,
            null, null, new BigDecimal("90.00"), MotivoRevisao.CARGA_HORARIA_NAO_IDENTIFICADA);
        when(textractService.analisarDocumento(any(), any(), any())).thenReturn(resultadoOcr);

        certificadoService.submeter("aluno@teste.com", 5L, arquivoTeste());

        Protocolo protocoloSalvo = capturarProtocoloSalvo();
        assertThat(protocoloSalvo.getCargaHorariaDeclarada()).isEqualTo(5);
        assertThat(protocoloSalvo.getMotivoRevisao()).isNull();
        assertThat(protocoloSalvo.getStatus()).isEqualTo(StatusProtocolo.AGUARDANDO_AUDITORIA);
    }

    @Test
    void submeter_deveManterFilaDeExcecaoQuandoCategoriaEhHorasFixasMasMotivoForBaixaConfianca() {
        CategoriaAtividade categoria = categoriaHorasFixas(5L, "Trabalho voluntário e doação de sangue", new BigDecimal("5.00"));
        prepararSubmissaoBasica(categoria);

        TextractExtractionResult resultadoOcr = new TextractExtractionResult(
            "Aluno Teste", new BigDecimal("40.00"), null, null,
            null, null, new BigDecimal("40.00"), MotivoRevisao.BAIXA_CONFIANCA_OCR);
        when(textractService.analisarDocumento(any(), any(), any())).thenReturn(resultadoOcr);

        certificadoService.submeter("aluno@teste.com", 5L, arquivoTeste());

        Protocolo protocoloSalvo = capturarProtocoloSalvo();
        assertThat(protocoloSalvo.getCargaHorariaDeclarada()).isNull();
        assertThat(protocoloSalvo.getMotivoRevisao()).isEqualTo(MotivoRevisao.BAIXA_CONFIANCA_OCR);
        assertThat(protocoloSalvo.getStatus()).isEqualTo(StatusProtocolo.REVISAO_NECESSARIA);
    }

    @Test
    void submeter_naoDeveAlterarCargaHorariaQuandoCategoriaEhPercentualSemCargaDetectada() {
        CategoriaAtividade categoria = CategoriaAtividade.builder()
            .id(6L)
            .nome("Cursos/Minicursos em outras instituições")
            .tetoHoras(40)
            .eixoAcademico(EixoAcademico.EXTENSAO)
            .modoCalculo(ModoCalculoCategoria.PERCENTUAL)
            .percentualAproveitamento(new BigDecimal("10.00"))
            .ativa(true)
            .build();
        prepararSubmissaoBasica(categoria);

        TextractExtractionResult resultadoOcr = new TextractExtractionResult(
            "Aluno Teste", new BigDecimal("95.00"), null, null,
            null, null, new BigDecimal("90.00"), MotivoRevisao.CARGA_HORARIA_NAO_IDENTIFICADA);
        when(textractService.analisarDocumento(any(), any(), any())).thenReturn(resultadoOcr);

        certificadoService.submeter("aluno@teste.com", 6L, arquivoTeste());

        Protocolo protocoloSalvo = capturarProtocoloSalvo();
        assertThat(protocoloSalvo.getCargaHorariaDeclarada()).isNull();
        assertThat(protocoloSalvo.getMotivoRevisao()).isEqualTo(MotivoRevisao.CARGA_HORARIA_NAO_IDENTIFICADA);
        assertThat(protocoloSalvo.getStatus()).isEqualTo(StatusProtocolo.REVISAO_NECESSARIA);
    }

    private CategoriaAtividade categoriaHorasFixas(Long id, String nome, BigDecimal horasFixas) {
        return CategoriaAtividade.builder()
            .id(id)
            .nome(nome)
            .tetoHoras(20)
            .eixoAcademico(EixoAcademico.EXTENSAO)
            .modoCalculo(ModoCalculoCategoria.HORAS_FIXAS)
            .horasFixasPorComprovante(horasFixas)
            .ativa(true)
            .build();
    }

    private void prepararSubmissaoBasica(CategoriaAtividade categoria) {
        Usuario aluno = Usuario.builder().id(1L).nome("Aluno Teste").email("aluno@teste.com").role(Role.ROLE_ALUNO).build();

        when(usuarioRepository.findByEmail("aluno@teste.com")).thenReturn(Optional.of(aluno));
        when(categoriaAtividadeRepository.findById(categoria.getId())).thenReturn(Optional.of(categoria));
        when(s3Service.calcularHashSha256(any())).thenReturn("hash-simulado");
        when(documentoRepository.existsByHashSha256("hash-simulado")).thenReturn(false);
        when(imagemPreProcessamentoService.preProcessar(any(), anyString())).thenReturn("conteudo-teste".getBytes());
        when(s3Service.uploadParaProcessar(any(), any(), anyString())).thenReturn("a-processar/simulado.pdf");
        when(protocoloRepository.save(any())).thenAnswer(invocacao -> invocacao.getArgument(0));
    }

    private MockMultipartFile arquivoTeste() {
        return new MockMultipartFile("arquivo", "certificado.pdf", "application/pdf", "conteudo-teste".getBytes());
    }

    private Protocolo capturarProtocoloSalvo() {
        ArgumentCaptor<Protocolo> captor = ArgumentCaptor.forClass(Protocolo.class);
        verify(protocoloRepository).save(captor.capture());
        return captor.getValue();
    }
}
