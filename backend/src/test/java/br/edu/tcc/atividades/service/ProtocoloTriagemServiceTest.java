package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Documento;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoAuditoria;
import br.edu.tcc.atividades.domain.enums.StatusPreliminarSugestao;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.dto.request.DecisaoAuditoriaRequest;
import br.edu.tcc.atividades.dto.response.SugestaoAproveitamentoResponse;
import br.edu.tcc.atividades.dto.response.TriagemItemResponse;
import br.edu.tcc.atividades.exception.DecisaoConcorrenteException;
import br.edu.tcc.atividades.exception.DecisaoEmAndamentoException;
import br.edu.tcc.atividades.exception.ProtocoloFinalizadoException;
import br.edu.tcc.atividades.exception.RegraNegocioException;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.DocumentoRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import jakarta.servlet.http.HttpServletRequest;

class ProtocoloTriagemServiceTest {

    private static final Long PROTOCOLO_ID = 1L;
    private static final Long DOCUMENTO_ID = 5L;
    private static final Sort ORDEM_FILA = Sort.by("dataEnvio");
    private static final Sort ORDEM_HISTORICO = Sort.by(Sort.Direction.DESC, "dataAtualizacao", "id");

    private ProtocoloRepository protocoloRepository;
    private AuditoriaService auditoriaService;
    private UsuarioRepository usuarioRepository;
    private DocumentoRepository documentoRepository;
    private RegraCalculoService regraCalculoService;
    private NotificacaoService notificacaoService;
    private S3Service s3Service;
    private ApplicationEventPublisher eventPublisher;
    private ProtocoloTriagemService protocoloTriagemService;

    @BeforeEach
    void setUp() {
        protocoloRepository = mock(ProtocoloRepository.class);
        documentoRepository = mock(DocumentoRepository.class);
        usuarioRepository = mock(UsuarioRepository.class);
        CategoriaAtividadeRepository categoriaAtividadeRepository = mock(CategoriaAtividadeRepository.class);
        s3Service = mock(S3Service.class);
        regraCalculoService = mock(RegraCalculoService.class);
        auditoriaService = mock(AuditoriaService.class);
        notificacaoService = mock(NotificacaoService.class);
        eventPublisher = mock(ApplicationEventPublisher.class);

        protocoloTriagemService = new ProtocoloTriagemService(
            protocoloRepository, documentoRepository, usuarioRepository, categoriaAtividadeRepository,
            s3Service, regraCalculoService, auditoriaService, notificacaoService, eventPublisher);
    }

    @ParameterizedTest
    @EnumSource(value = AcaoAuditoria.class, names = {"APROVAR", "REJEITAR"})
    void decidir_devePublicarArquivamentoDoDocumentoSemMoverArquivoDentroDaTransacao(AcaoAuditoria acao) {
        prepararDecisao();
        when(regraCalculoService.calcular(any(), any(), any())).thenReturn(new SugestaoAproveitamentoResponse(
            BigDecimal.TEN, StatusPreliminarSugestao.SUGERIDO_APROVADO, BigDecimal.TEN, BigDecimal.TEN));

        protocoloTriagemService.decidir(PROTOCOLO_ID,
            new DecisaoAuditoriaRequest(acao, null, null, "Parecer"), "coordenador@teste.com", mock(HttpServletRequest.class));

        verify(eventPublisher).publishEvent(new DocumentoDecididoEvent(
            DOCUMENTO_ID, "a-processar/simulado.pdf", 2L, PROTOCOLO_ID, "hash", "pdf"));
        verify(s3Service, never()).copiarParaProcessados(any(), any(), any(), any(), any());
        verify(s3Service, never()).excluir(any());
    }

    @Test
    void decidir_cancelar_naoDevePublicarArquivamentoDoDocumento() {
        prepararDecisao();

        protocoloTriagemService.decidir(PROTOCOLO_ID,
            new DecisaoAuditoriaRequest(AcaoAuditoria.CANCELAR, null, null, null), "coordenador@teste.com", mock(HttpServletRequest.class));

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void decidir_aprovar_deveNotificarAlunoComStatusPreliminarDoMotor() {
        Protocolo protocolo = prepararDecisao();
        when(regraCalculoService.calcular(any(), any(), any())).thenReturn(new SugestaoAproveitamentoResponse(
            BigDecimal.ZERO, StatusPreliminarSugestao.TETO_CATEGORIA_EXCEDIDO, BigDecimal.ZERO, BigDecimal.TEN));

        protocoloTriagemService.decidir(PROTOCOLO_ID,
            new DecisaoAuditoriaRequest(AcaoAuditoria.APROVAR, null, null, null), "coordenador@teste.com", mock(HttpServletRequest.class));

        verify(notificacaoService).notificarAprovacao(protocolo, StatusPreliminarSugestao.TETO_CATEGORIA_EXCEDIDO);
        verify(notificacaoService, never()).notificarRejeicao(any());
    }

    @Test
    void decidir_rejeitar_deveNotificarAlunoComJustificativaGravadaNoProtocolo() {
        Protocolo protocolo = prepararDecisao();

        protocoloTriagemService.decidir(PROTOCOLO_ID,
            new DecisaoAuditoriaRequest(AcaoAuditoria.REJEITAR, null, null, "Documento ilegível"),
            "coordenador@teste.com", mock(HttpServletRequest.class));

        ArgumentCaptor<Protocolo> captor = ArgumentCaptor.forClass(Protocolo.class);
        verify(notificacaoService).notificarRejeicao(captor.capture());
        assertThat(captor.getValue()).isSameAs(protocolo);
        assertThat(captor.getValue().getJustificativaDecisao()).isEqualTo("Documento ilegível");
        verify(notificacaoService, never()).notificarAprovacao(any(), any());
    }

    @Test
    void decidir_cancelar_naoDeveNotificarAluno() {
        prepararDecisao();

        protocoloTriagemService.decidir(PROTOCOLO_ID,
            new DecisaoAuditoriaRequest(AcaoAuditoria.CANCELAR, null, null, null), "coordenador@teste.com", mock(HttpServletRequest.class));

        verifyNoInteractions(notificacaoService);
    }

    @Test
    void decidir_rejeitarSemJustificativa_naoDeveNotificarAluno() {
        prepararDecisao();

        assertThatThrownBy(() -> protocoloTriagemService.decidir(PROTOCOLO_ID,
            new DecisaoAuditoriaRequest(AcaoAuditoria.REJEITAR, null, null, "  "), "coordenador@teste.com", mock(HttpServletRequest.class)))
            .isInstanceOf(RegraNegocioException.class);

        verifyNoInteractions(notificacaoService);
    }

    @ParameterizedTest
    @EnumSource(value = AcaoAuditoria.class, names = {"APROVAR", "REJEITAR"})
    void decidir_quandoVersaoEstaDesatualizada_deveRecusarSemLogNotificacaoNemEvento(AcaoAuditoria acao) {
        prepararDecisao();
        when(regraCalculoService.calcular(any(), any(), any())).thenReturn(new SugestaoAproveitamentoResponse(
            BigDecimal.TEN, StatusPreliminarSugestao.SUGERIDO_APROVADO, BigDecimal.TEN, BigDecimal.TEN));
        when(protocoloRepository.saveAndFlush(any())).thenThrow(new ObjectOptimisticLockingFailureException(Protocolo.class, PROTOCOLO_ID));
        DecisaoAuditoriaRequest request = new DecisaoAuditoriaRequest(acao, null, null, "Parecer");
        HttpServletRequest httpRequest = mock(HttpServletRequest.class);

        assertThatThrownBy(() -> protocoloTriagemService.decidir(PROTOCOLO_ID, request, "coordenador@teste.com", httpRequest))
            .isInstanceOf(DecisaoConcorrenteException.class)
            .hasMessage("Este certificado acabou de ser decidido por outro coordenador. Recarregue a página.");

        verifyNoInteractions(auditoriaService, notificacaoService, eventPublisher);
    }

    @Test
    void decidir_aprovar_deveTravarOAlunoAntesDoCalculoEDaGravacao() {
        Protocolo protocolo = prepararDecisao();
        when(regraCalculoService.calcular(any(), any(), any())).thenReturn(new SugestaoAproveitamentoResponse(
            BigDecimal.TEN, StatusPreliminarSugestao.SUGERIDO_APROVADO, BigDecimal.TEN, BigDecimal.TEN));

        protocoloTriagemService.decidir(PROTOCOLO_ID,
            new DecisaoAuditoriaRequest(AcaoAuditoria.APROVAR, null, null, null), "coordenador@teste.com", mock(HttpServletRequest.class));

        InOrder ordem = inOrder(usuarioRepository, regraCalculoService, protocoloRepository);
        ordem.verify(usuarioRepository).travarParaDecisao(protocolo.getAluno().getId());
        ordem.verify(regraCalculoService).calcular(any(), any(), any());
        ordem.verify(protocoloRepository).saveAndFlush(protocolo);
    }

    @Test
    void decidir_aprovar_quandoOLockEstoura_deveRecusarSemCalcularNemGravar() {
        prepararDecisao();
        when(usuarioRepository.travarParaDecisao(any())).thenThrow(new PessimisticLockingFailureException("lock timeout"));
        DecisaoAuditoriaRequest request = new DecisaoAuditoriaRequest(AcaoAuditoria.APROVAR, null, null, null);
        HttpServletRequest httpRequest = mock(HttpServletRequest.class);

        assertThatThrownBy(() -> protocoloTriagemService.decidir(PROTOCOLO_ID, request, "coordenador@teste.com", httpRequest))
            .isInstanceOf(DecisaoEmAndamentoException.class)
            .hasMessage("Outra decisão deste aluno está em andamento. Tente novamente em instantes.");

        verifyNoInteractions(regraCalculoService, auditoriaService, notificacaoService, eventPublisher);
        verify(protocoloRepository, never()).saveAndFlush(any());
    }

    @Test
    void decidir_aprovar_quandoOLimiteEstouraNaGravacao_deveRecusarSemLogNotificacaoNemEvento() {
        prepararDecisao();
        when(regraCalculoService.calcular(any(), any(), any())).thenReturn(new SugestaoAproveitamentoResponse(
            BigDecimal.TEN, StatusPreliminarSugestao.SUGERIDO_APROVADO, BigDecimal.TEN, BigDecimal.TEN));
        when(protocoloRepository.saveAndFlush(any())).thenThrow(new PessimisticLockingFailureException("lock timeout"));
        DecisaoAuditoriaRequest request = new DecisaoAuditoriaRequest(AcaoAuditoria.APROVAR, null, null, null);
        HttpServletRequest httpRequest = mock(HttpServletRequest.class);

        assertThatThrownBy(() -> protocoloTriagemService.decidir(PROTOCOLO_ID, request, "coordenador@teste.com", httpRequest))
            .isInstanceOf(DecisaoEmAndamentoException.class);

        verifyNoInteractions(auditoriaService, notificacaoService, eventPublisher);
    }

    @ParameterizedTest
    @EnumSource(value = AcaoAuditoria.class, names = {"REJEITAR", "CANCELAR"})
    void decidir_semAlterarOSaldo_naoDeveTravarOAluno(AcaoAuditoria acao) {
        prepararDecisao();

        protocoloTriagemService.decidir(PROTOCOLO_ID,
            new DecisaoAuditoriaRequest(acao, null, null, "Parecer"), "coordenador@teste.com", mock(HttpServletRequest.class));

        verify(usuarioRepository, never()).travarParaDecisao(any());
    }

    @Test
    void decidir_aprovar_deveGravarOProtocoloAntesDoEventoDoLogEDaNotificacao() {
        Protocolo protocolo = prepararDecisao();
        when(regraCalculoService.calcular(any(), any(), any())).thenReturn(new SugestaoAproveitamentoResponse(
            BigDecimal.TEN, StatusPreliminarSugestao.SUGERIDO_APROVADO, BigDecimal.TEN, BigDecimal.TEN));

        protocoloTriagemService.decidir(PROTOCOLO_ID,
            new DecisaoAuditoriaRequest(AcaoAuditoria.APROVAR, null, null, null), "coordenador@teste.com", mock(HttpServletRequest.class));

        InOrder ordem = inOrder(regraCalculoService, protocoloRepository, eventPublisher, auditoriaService, notificacaoService);
        ordem.verify(regraCalculoService).calcular(any(), any(), any());
        ordem.verify(protocoloRepository).saveAndFlush(protocolo);
        ordem.verify(eventPublisher).publishEvent(any(DocumentoDecididoEvent.class));
        ordem.verify(auditoriaService).registrar(any(), any(), any(), any(), any());
        ordem.verify(notificacaoService).notificarAprovacao(protocolo, StatusPreliminarSugestao.SUGERIDO_APROVADO);
    }

    @Test
    void decidir_cancelar_naoDeveGravarOProtocolo() {
        prepararDecisao();

        protocoloTriagemService.decidir(PROTOCOLO_ID,
            new DecisaoAuditoriaRequest(AcaoAuditoria.CANCELAR, null, null, null), "coordenador@teste.com", mock(HttpServletRequest.class));

        verify(protocoloRepository, never()).saveAndFlush(any());
        verify(auditoriaService).registrar(any(), any(), eq(AcaoAuditoria.CANCELAR), isNull(), any());
    }

    private Protocolo prepararDecisao() {
        Usuario aluno = Usuario.builder().id(2L).nome("Ana Souza").build();
        Usuario coordenador = Usuario.builder().id(3L).nome("Coordenador").email("coordenador@teste.com").build();
        CategoriaAtividade categoria = CategoriaAtividade.builder().id(4L).nome("Monitoria").build();
        Protocolo protocolo = Protocolo.builder()
            .id(PROTOCOLO_ID)
            .aluno(aluno)
            .categoria(categoria)
            .status(StatusProtocolo.AGUARDANDO_AUDITORIA)
            .cargaHorariaDeclarada(40)
            .build();
        Documento documento = Documento.builder().id(DOCUMENTO_ID).protocolo(protocolo).path("a-processar/simulado.pdf")
            .nomeArquivoOriginal("certificado.pdf").hashSha256("hash").build();

        when(protocoloRepository.findById(PROTOCOLO_ID)).thenReturn(Optional.of(protocolo));
        when(usuarioRepository.findByEmail("coordenador@teste.com")).thenReturn(Optional.of(coordenador));
        when(documentoRepository.findByProtocoloId(PROTOCOLO_ID)).thenReturn(Optional.of(documento));
        when(s3Service.extrairExtensao("certificado.pdf")).thenReturn("pdf");
        return protocolo;
    }

    @ParameterizedTest
    @EnumSource(value = StatusProtocolo.class, names = {"APROVADO", "REJEITADO"})
    void decidir_deveRecusarNovaDecisaoQuandoProtocoloJaFinalizado(StatusProtocolo statusFinal) {
        Protocolo protocolo = Protocolo.builder().id(PROTOCOLO_ID).status(statusFinal).build();
        when(protocoloRepository.findById(PROTOCOLO_ID)).thenReturn(Optional.of(protocolo));

        DecisaoAuditoriaRequest request = new DecisaoAuditoriaRequest(AcaoAuditoria.APROVAR, null, null, null);
        HttpServletRequest httpRequest = mock(HttpServletRequest.class);

        assertThatThrownBy(() ->
            protocoloTriagemService.decidir(PROTOCOLO_ID, request, "coordenador@teste.com", httpRequest))
            .isInstanceOf(ProtocoloFinalizadoException.class)
            .hasMessage("Protocolo já finalizado não permite novas decisões.");

        verifyNoInteractions(usuarioRepository);
        verify(auditoriaService, never()).registrar(any(), any(), any(), any(), any());
        verifyNoInteractions(notificacaoService);
    }

    @ParameterizedTest
    @EnumSource(value = StatusProtocolo.class, names = {"APROVADO", "REJEITADO"})
    void decidir_deveRecusarCancelamentoQuandoProtocoloJaFinalizado(StatusProtocolo statusFinal) {
        Protocolo protocolo = Protocolo.builder().id(PROTOCOLO_ID).status(statusFinal).build();
        when(protocoloRepository.findById(PROTOCOLO_ID)).thenReturn(Optional.of(protocolo));

        DecisaoAuditoriaRequest request = new DecisaoAuditoriaRequest(AcaoAuditoria.CANCELAR, null, null, null);
        HttpServletRequest httpRequest = mock(HttpServletRequest.class);

        assertThatThrownBy(() ->
            protocoloTriagemService.decidir(PROTOCOLO_ID, request, "coordenador@teste.com", httpRequest))
            .isInstanceOf(ProtocoloFinalizadoException.class)
            .hasMessage("Protocolo já finalizado não permite novas decisões.");
    }

    @Test
    void listarTriagem_deveUsarStatusPadraoQuandoNaoInformado() {
        Pageable pageable = PageRequest.of(0, 10);
        when(protocoloRepository.buscarPorFiltros(any(), any(), any(), any()))
            .thenReturn(new PageImpl<>(List.of()));

        protocoloTriagemService.listarTriagem(null, null, null, pageable);

        verify(protocoloRepository).buscarPorFiltros(
            eq(List.of(StatusProtocolo.AGUARDANDO_AUDITORIA)), isNull(), isNull(), eq(PageRequest.of(0, 10, ORDEM_FILA)));
    }

    @Test
    void listarTriagem_deveRepassarCategoriaETermoBuscaTrimado() {
        Pageable pageable = PageRequest.of(0, 10);
        List<StatusProtocolo> statusFiltro = List.of(StatusProtocolo.REVISAO_NECESSARIA);
        when(protocoloRepository.buscarPorFiltros(any(), any(), any(), any()))
            .thenReturn(new PageImpl<>(List.of()));

        protocoloTriagemService.listarTriagem(statusFiltro, 5L, "  joão  ", pageable);

        verify(protocoloRepository).buscarPorFiltros(eq(statusFiltro), eq(5L), eq("joão"), eq(PageRequest.of(0, 10, ORDEM_FILA)));
    }

    @Test
    void listarTriagem_deveConverterTermoBuscaEmBrancoParaNulo() {
        Pageable pageable = PageRequest.of(0, 10);
        when(protocoloRepository.buscarPorFiltros(any(), any(), any(), any()))
            .thenReturn(new PageImpl<>(List.of()));

        protocoloTriagemService.listarTriagem(null, null, "   ", pageable);

        verify(protocoloRepository).buscarPorFiltros(any(), isNull(), isNull(), eq(PageRequest.of(0, 10, ORDEM_FILA)));
    }

    @ParameterizedTest
    @MethodSource("filtrosSomenteFinalizados")
    void listarTriagem_deveOrdenarPelaDecisaoMaisRecenteQuandoOFiltroSoTemFinalizados(List<StatusProtocolo> status) {
        assertThat(ordemUsadaNaConsulta(status, PageRequest.of(0, 10))).isEqualTo(ORDEM_HISTORICO);
    }

    @ParameterizedTest
    @MethodSource("filtrosComProtocoloNaFila")
    void listarTriagem_deveManterAOrdemDeFilaQuandoOFiltroTemProtocoloNaoFinalizado(List<StatusProtocolo> status) {
        assertThat(ordemUsadaNaConsulta(status, PageRequest.of(0, 10))).isEqualTo(ORDEM_FILA);
    }

    @Test
    void listarTriagem_deveIgnorarOSortDoClienteEPreservarPaginaETamanho() {
        Pageable comSortDoCliente = PageRequest.of(3, 7, Sort.by("aluno.senhaHash"));
        when(protocoloRepository.buscarPorFiltros(any(), any(), any(), any()))
            .thenReturn(new PageImpl<>(List.of()));

        protocoloTriagemService.listarTriagem(List.of(StatusProtocolo.APROVADO), null, null, comSortDoCliente);
        protocoloTriagemService.listarTriagem(List.of(StatusProtocolo.AGUARDANDO_AUDITORIA), null, null, comSortDoCliente);

        verify(protocoloRepository).buscarPorFiltros(any(), isNull(), isNull(), eq(PageRequest.of(3, 7, ORDEM_HISTORICO)));
        verify(protocoloRepository).buscarPorFiltros(any(), isNull(), isNull(), eq(PageRequest.of(3, 7, ORDEM_FILA)));
    }

    private static Stream<List<StatusProtocolo>> filtrosSomenteFinalizados() {
        return Stream.of(
            List.of(StatusProtocolo.APROVADO, StatusProtocolo.REJEITADO),
            List.of(StatusProtocolo.APROVADO),
            List.of(StatusProtocolo.REJEITADO));
    }

    private static Stream<List<StatusProtocolo>> filtrosComProtocoloNaFila() {
        return Stream.of(
            List.of(StatusProtocolo.AGUARDANDO_AUDITORIA),
            List.of(StatusProtocolo.REVISAO_NECESSARIA),
            List.of(StatusProtocolo.APROVADO, StatusProtocolo.AGUARDANDO_AUDITORIA));
    }

    private Sort ordemUsadaNaConsulta(List<StatusProtocolo> status, Pageable pageable) {
        when(protocoloRepository.buscarPorFiltros(any(), any(), any(), any()))
            .thenReturn(new PageImpl<>(List.of()));

        protocoloTriagemService.listarTriagem(status, null, null, pageable);

        ArgumentCaptor<Pageable> usado = ArgumentCaptor.forClass(Pageable.class);
        verify(protocoloRepository).buscarPorFiltros(any(), any(), any(), usado.capture());
        return usado.getValue().getSort();
    }

    @Test
    void listarTriagem_deveMapearAlunoECategoriaDoProtocoloNoItemRetornado() {
        Usuario aluno = Usuario.builder().id(1L).nome("Ana Souza").matricula("2023001").build();
        CategoriaAtividade categoria = CategoriaAtividade.builder().id(2L).nome("Monitoria").build();
        Protocolo protocolo = Protocolo.builder()
            .id(10L)
            .aluno(aluno)
            .categoria(categoria)
            .status(StatusProtocolo.AGUARDANDO_AUDITORIA)
            .build();
        Pageable pageable = PageRequest.of(0, 10);
        when(protocoloRepository.buscarPorFiltros(any(), any(), any(), any()))
            .thenReturn(new PageImpl<>(List.of(protocolo)));

        Page<TriagemItemResponse> resultado = protocoloTriagemService.listarTriagem(null, null, "Ana", pageable);

        assertThat(resultado.getContent()).hasSize(1);
        TriagemItemResponse item = resultado.getContent().get(0);
        assertThat(item.alunoNome()).isEqualTo("Ana Souza");
        assertThat(item.alunoMatricula()).isEqualTo("2023001");
        assertThat(item.categoriaNome()).isEqualTo("Monitoria");
    }
}
