package br.edu.tcc.atividades.service;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Documento;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoAuditoria;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.dto.request.DecisaoAuditoriaRequest;
import br.edu.tcc.atividades.dto.request.SimulacaoRecalculoRequest;
import br.edu.tcc.atividades.dto.response.ProtocoloResponse;
import br.edu.tcc.atividades.dto.response.SplitScreenResponse;
import br.edu.tcc.atividades.dto.response.SugestaoAproveitamentoResponse;
import br.edu.tcc.atividades.dto.response.TriagemItemResponse;
import br.edu.tcc.atividades.exception.DecisaoConcorrenteException;
import br.edu.tcc.atividades.exception.DecisaoEmAndamentoException;
import br.edu.tcc.atividades.exception.ProtocoloFinalizadoException;
import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.exception.RegraNegocioException;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.DocumentoRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ProtocoloTriagemService {

    private static final Set<StatusProtocolo> STATUS_FINALIZADOS = EnumSet.of(StatusProtocolo.APROVADO, StatusProtocolo.REJEITADO);
    private static final Sort ORDEM_FILA = Sort.by("dataEnvio");
    private static final Sort ORDEM_HISTORICO = Sort.by(Sort.Direction.DESC, "dataAtualizacao", "id");

    private final ProtocoloRepository protocoloRepository;
    private final DocumentoRepository documentoRepository;
    private final UsuarioRepository usuarioRepository;
    private final CategoriaAtividadeRepository categoriaAtividadeRepository;
    private final S3Service s3Service;
    private final RegraCalculoService regraCalculoService;
    private final AuditoriaService auditoriaService;
    private final NotificacaoService notificacaoService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public Page<TriagemItemResponse> listarTriagem(List<StatusProtocolo> status, Long categoriaId, String termoBusca,
                                                     Pageable pageable) {
        List<StatusProtocolo> statusFiltro = (status == null || status.isEmpty())
            ? List.of(StatusProtocolo.AGUARDANDO_AUDITORIA)
            : status;
        String termoFiltro = StringUtils.hasText(termoBusca) ? termoBusca.trim() : null;

        Sort ordem = STATUS_FINALIZADOS.containsAll(statusFiltro) ? ORDEM_HISTORICO : ORDEM_FILA;
        Pageable paginaOrdenada = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), ordem);

        Page<Protocolo> pagina = protocoloRepository.buscarPorFiltros(statusFiltro, categoriaId, termoFiltro, paginaOrdenada);

        return pagina.map(this::mapToTriagemItem);
    }

    @Transactional(readOnly = true)
    public SplitScreenResponse splitScreen(Long protocoloId) {
        Protocolo protocolo = buscarProtocolo(protocoloId);
        Documento documento = buscarDocumento(protocoloId);
        String presignedUrl = s3Service.gerarPresignedUrl(documento.getPath());

        return new SplitScreenResponse(
            protocolo.getId(),
            presignedUrl,
            protocolo.getAluno().getNome(),
            protocolo.getAluno().getId(),
            protocolo.getCategoria().getId(),
            protocolo.getCategoria().getNome(),
            protocolo.getStatus(),
            protocolo.getMotivoRevisao(),
            documento.getNomeAlunoDetectado(),
            documento.getConfiancaNome(),
            documento.getCargaHorariaDocumento(),
            documento.getConfiancaCargaHoraria(),
            documento.getDataEvento(),
            documento.getConfiancaDataEvento(),
            documento.getConfiancaOcr(),
            protocolo.getCargaHorariaAproveitada(),
            protocolo.getDataAtualizacao(),
            protocolo.getJustificativaDecisao(),
            protocolo.getAvaliadoPor() != null ? protocolo.getAvaliadoPor().getNome() : null);
    }

    @Transactional(readOnly = true)
    public SugestaoAproveitamentoResponse simularRecalculo(Long protocoloId, SimulacaoRecalculoRequest request) {
        Protocolo protocolo = buscarProtocolo(protocoloId);
        return regraCalculoService.calcular(
            protocolo.getAluno().getId(), request.categoriaId(), request.cargaHorariaDeclarada());
    }

    @Transactional
    public ProtocoloResponse decidir(Long protocoloId, DecisaoAuditoriaRequest request, String emailCoordenador,
                                      HttpServletRequest httpRequest) {
        Protocolo protocolo = buscarProtocolo(protocoloId);

        if (protocolo.getStatus() == StatusProtocolo.APROVADO || protocolo.getStatus() == StatusProtocolo.REJEITADO) {
            throw new ProtocoloFinalizadoException();
        }

        Usuario coordenador = usuarioRepository.findByEmail(emailCoordenador)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado: " + emailCoordenador));

        AcaoAuditoria acao = request.acao();

        if (acao == AcaoAuditoria.REJEITAR && !StringUtils.hasText(request.justificativa())) {
            throw new RegraNegocioException("Justificativa é obrigatória para rejeitar um protocolo.");
        }

        if (acao == AcaoAuditoria.CANCELAR) {
            auditoriaService.registrar(coordenador, protocolo, acao, request.justificativa(), httpRequest);
            return ProtocoloMapper.toResponse(protocolo);
        }

        CategoriaAtividade categoriaFinal = request.categoriaId() != null
            ? categoriaAtividadeRepository.findById(request.categoriaId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Categoria não encontrada: id=" + request.categoriaId()))
            : protocolo.getCategoria();
        Integer cargaFinal = request.cargaHorariaDeclarada() != null
            ? request.cargaHorariaDeclarada()
            : protocolo.getCargaHorariaDeclarada();

        SugestaoAproveitamentoResponse sugestao = acao == AcaoAuditoria.APROVAR
            ? calcularComSaldoTravado(protocolo.getAluno().getId(), categoriaFinal.getId(), cargaFinal)
            : null;

        protocolo.setCategoria(categoriaFinal);
        protocolo.setCargaHorariaDeclarada(cargaFinal);
        protocolo.setCargaHorariaAproveitada(sugestao != null ? sugestao.horasAproveitaveisSugeridas() : BigDecimal.ZERO);
        protocolo.setStatus(acao == AcaoAuditoria.APROVAR ? StatusProtocolo.APROVADO : StatusProtocolo.REJEITADO);
        protocolo.setJustificativaDecisao(request.justificativa());
        protocolo.setAvaliadoPor(coordenador);

        gravarDecisao(protocolo);

        Documento documento = buscarDocumento(protocoloId);
        String extensao = s3Service.extrairExtensao(documento.getNomeArquivoOriginal());
        eventPublisher.publishEvent(new DocumentoDecididoEvent(documento.getId(), documento.getPath(),
            protocolo.getAluno().getId(), protocolo.getId(), documento.getHashSha256(), extensao));

        auditoriaService.registrar(coordenador, protocolo, acao, request.justificativa(), httpRequest);

        if (acao == AcaoAuditoria.APROVAR) {
            notificacaoService.notificarAprovacao(protocolo, sugestao.statusPreliminar());
        } else {
            notificacaoService.notificarRejeicao(protocolo);
        }

        return ProtocoloMapper.toResponse(protocolo);
    }

    /**
     * A versão protege um protocolo, não o saldo do aluno: sem o lock, aprovações simultâneas de protocolos diferentes
     * leriam o mesmo saldo. Em READ COMMITTED, as somas do cálculo já enxergam a aprovação que liberou o lock.
     */
    private SugestaoAproveitamentoResponse calcularComSaldoTravado(Long alunoId, Long categoriaId, Integer carga) {
        try {
            usuarioRepository.limitarEsperaDeLock();
            usuarioRepository.travarParaDecisao(alunoId);
        } catch (PessimisticLockingFailureException ex) {
            throw new DecisaoEmAndamentoException(ex);
        }
        return regraCalculoService.calcular(alunoId, categoriaId, carga);
    }

    /**
     * O flush explícito garante o conflito de versão aqui, antes de qualquer log, notificação ou evento. Na aprovação,
     * o limite de espera do lock também vale para este UPDATE.
     */
    private void gravarDecisao(Protocolo protocolo) {
        try {
            protocoloRepository.saveAndFlush(protocolo);
        } catch (OptimisticLockingFailureException ex) {
            throw new DecisaoConcorrenteException(ex);
        } catch (PessimisticLockingFailureException ex) {
            throw new DecisaoEmAndamentoException(ex);
        }
    }

    private Protocolo buscarProtocolo(Long id) {
        return protocoloRepository.findById(id)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Protocolo não encontrado: id=" + id));
    }

    private Documento buscarDocumento(Long protocoloId) {
        return documentoRepository.findByProtocoloId(protocoloId)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Documento não encontrado para o protocolo: id=" + protocoloId));
    }

    private TriagemItemResponse mapToTriagemItem(Protocolo protocolo) {
        return new TriagemItemResponse(
            protocolo.getId(),
            protocolo.getAluno().getNome(),
            protocolo.getAluno().getMatricula(),
            protocolo.getCategoria().getNome(),
            protocolo.getStatus(),
            protocolo.getMotivoRevisao(),
            protocolo.getCargaHorariaDeclarada(),
            protocolo.getCargaHorariaAproveitada(),
            protocolo.getDataEnvio(),
            protocolo.getDataAtualizacao(),
            protocolo.getJustificativaDecisao(),
            protocolo.getAvaliadoPor() != null ? protocolo.getAvaliadoPor().getNome() : null);
    }
}
