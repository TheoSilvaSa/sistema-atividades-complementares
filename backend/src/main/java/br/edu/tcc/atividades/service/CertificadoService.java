package br.edu.tcc.atividades.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Documento;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.MotivoRevisao;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.dto.response.DashboardAlunoResponse;
import br.edu.tcc.atividades.dto.response.DocumentoResponse;
import br.edu.tcc.atividades.dto.response.HorasPorCategoriaResponse;
import br.edu.tcc.atividades.dto.response.ProtocoloResponse;
import br.edu.tcc.atividades.exception.DuplicidadeDocumentoException;
import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.exception.RegraNegocioException;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.DocumentoRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CertificadoService {

    private static final Set<String> TIPOS_PERMITIDOS = Set.of("application/pdf", "image/png", "image/jpeg");
    private static final long TAMANHO_MAXIMO_BYTES = 5L * 1024 * 1024;

    private final UsuarioRepository usuarioRepository;
    private final CategoriaAtividadeRepository categoriaAtividadeRepository;
    private final ProtocoloRepository protocoloRepository;
    private final DocumentoRepository documentoRepository;
    private final S3Service s3Service;
    private final ImagemPreProcessamentoService imagemPreProcessamentoService;
    private final TextractService textractService;
    private final NotificacaoService notificacaoService;

    @Transactional
    public ProtocoloResponse submeter(String emailAluno, Long categoriaId, MultipartFile arquivo) {
        Usuario aluno = buscarAluno(emailAluno);
        CategoriaAtividade categoria = categoriaAtividadeRepository.findById(categoriaId)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Categoria não encontrada: id=" + categoriaId));

        if (!categoria.isAtiva()) {
            throw new RegraNegocioException("Categoria '" + categoria.getNome() + "' está inativa e não aceita novas submissões.");
        }

        validarArquivo(arquivo);

        byte[] conteudo = lerBytes(arquivo);
        String contentType = arquivo.getContentType();

        String hash = s3Service.calcularHashSha256(conteudo);
        if (documentoRepository.existsByHashSha256(hash)) {
            throw new DuplicidadeDocumentoException("Este arquivo já foi enviado anteriormente.");
        }

        byte[] conteudoParaOcr = imagemPreProcessamentoService.preProcessar(conteudo, contentType);
        String keyAProcessar = s3Service.uploadParaProcessar(conteudo, arquivo.getOriginalFilename(), contentType);

        TextractExtractionResult resultadoOcr = textractService.analisarDocumento(conteudoParaOcr, contentType, aluno.getNome());
        resultadoOcr = aplicarCargaHorariaTabeladaSeAplicavel(categoria, resultadoOcr);

        StatusProtocolo status = resultadoOcr.motivoRevisao() != null
            ? StatusProtocolo.REVISAO_NECESSARIA
            : StatusProtocolo.AGUARDANDO_AUDITORIA;

        Protocolo protocolo = protocoloRepository.save(Protocolo.builder()
            .aluno(aluno)
            .categoria(categoria)
            .status(status)
            .motivoRevisao(resultadoOcr.motivoRevisao())
            .cargaHorariaDeclarada(resultadoOcr.cargaHorariaDeclarada())
            .build());

        documentoRepository.save(Documento.builder()
            .protocolo(protocolo)
            .path(keyAProcessar)
            .nomeArquivoOriginal(arquivo.getOriginalFilename())
            .contentType(contentType)
            .tamanhoBytes(arquivo.getSize())
            .hashSha256(hash)
            .nomeAlunoDetectado(resultadoOcr.nomeAlunoDetectado())
            .confiancaNome(resultadoOcr.confiancaNome())
            .dataEvento(resultadoOcr.dataEvento())
            .confiancaDataEvento(resultadoOcr.confiancaDataEvento())
            .cargaHorariaDocumento(resultadoOcr.cargaHorariaDeclarada())
            .confiancaCargaHoraria(resultadoOcr.confiancaCargaHoraria())
            .confiancaOcr(resultadoOcr.confiancaOcr())
            .build());

        if (status == StatusProtocolo.REVISAO_NECESSARIA) {
            notificacaoService.notificarRevisaoNecessaria(protocolo);
        }

        return ProtocoloMapper.toResponse(protocolo);
    }

    @Transactional(readOnly = true)
    public List<ProtocoloResponse> listarHistorico(String emailAluno) {
        Usuario aluno = buscarAluno(emailAluno);
        return protocoloRepository.findByAlunoIdOrderByDataEnvioDesc(aluno.getId()).stream()
            .map(ProtocoloMapper::toResponse)
            .toList();
    }

    @Transactional(readOnly = true)
    public DashboardAlunoResponse dashboard(String emailAluno) {
        Usuario aluno = buscarAluno(emailAluno);
        if (aluno.getCurso() == null) {
            throw new RegraNegocioException("Aluno '" + aluno.getNome() + "' não possui curso vinculado.");
        }

        Integer cargaHorariaComplementarExigida = aluno.getCurso().getCargaHorariaComplementarExigida();
        BigDecimal totalAproveitado = Objects.requireNonNullElse(
                protocoloRepository.somarHorasAprovadasPorAluno(aluno.getId(), StatusProtocolo.APROVADO), BigDecimal.ZERO)
            .setScale(0, RoundingMode.FLOOR);

        BigDecimal percentualConcluido = cargaHorariaComplementarExigida == null || cargaHorariaComplementarExigida <= 0
            ? BigDecimal.ZERO
            : totalAproveitado.multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(cargaHorariaComplementarExigida), 0, RoundingMode.FLOOR);

        List<HorasPorCategoriaResponse> distribuicaoPorCategoria = Objects.requireNonNullElse(
            protocoloRepository.somarHorasAprovadasPorCategoriaAgrupado(aluno.getId(), StatusProtocolo.APROVADO), List.of());

        return new DashboardAlunoResponse(
            cargaHorariaComplementarExigida, totalAproveitado, percentualConcluido, distribuicaoPorCategoria);
    }

    @Transactional(readOnly = true)
    public DocumentoResponse obterDocumento(Long protocoloId, String emailAluno) {
        Usuario aluno = buscarAluno(emailAluno);
        Protocolo protocolo = protocoloRepository.findById(protocoloId)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Protocolo não encontrado: id=" + protocoloId));

        if (!protocolo.getAluno().getEmail().equals(aluno.getEmail())) {
            throw new RecursoNaoEncontradoException("Protocolo não encontrado: id=" + protocoloId);
        }

        Documento documento = documentoRepository.findByProtocoloId(protocoloId)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Documento não encontrado para o protocolo: id=" + protocoloId));

        return new DocumentoResponse(s3Service.gerarPresignedUrl(documento.getPath()));
    }

    /**
     * Categorias de carga horária tabelada (ex.: "Trabalho voluntário", 5h fixas) atestam a
     * ocorrência de um fato, não trazem número impresso no comprovante — cobrar isso do OCR
     * gera fila de exceção indevida e, pior, faria o motor de cálculo zerar o aproveitamento
     * (RegraPadraoAproveitamentoStrategy trata carga nula como "abaixo do piso"). Quando o
     * único problema identificado foi a ausência de carga horária, assume-se o valor definido
     * no regulamento para a categoria. Outros gatilhos (baixa confiança, divergência de nome)
     * continuam valendo normalmente.
     */
    private TextractExtractionResult aplicarCargaHorariaTabeladaSeAplicavel(CategoriaAtividade categoria,
                                                                             TextractExtractionResult resultadoOcr) {
        boolean categoriaTemCargaTabelada = categoria.getModoCalculo() == ModoCalculoCategoria.HORAS_FIXAS;
        boolean unicoProblemaFoiCargaHorariaAusente = resultadoOcr.motivoRevisao() == MotivoRevisao.CARGA_HORARIA_NAO_IDENTIFICADA;

        if (!categoriaTemCargaTabelada || !unicoProblemaFoiCargaHorariaAusente) {
            return resultadoOcr;
        }

        return new TextractExtractionResult(
            resultadoOcr.nomeAlunoDetectado(),
            resultadoOcr.confiancaNome(),
            categoria.getHorasFixasPorComprovante().intValue(),
            resultadoOcr.confiancaCargaHoraria(),
            resultadoOcr.dataEvento(),
            resultadoOcr.confiancaDataEvento(),
            resultadoOcr.confiancaOcr(),
            null);
    }

    private void validarArquivo(MultipartFile arquivo) {
        if (arquivo == null || arquivo.isEmpty()) {
            throw new RegraNegocioException("Arquivo do certificado é obrigatório.");
        }
        if (arquivo.getSize() > TAMANHO_MAXIMO_BYTES) {
            throw new RegraNegocioException("Arquivo excede o tamanho máximo permitido (5MB).");
        }
        String contentType = arquivo.getContentType();
        if (contentType == null || !TIPOS_PERMITIDOS.contains(contentType.toLowerCase(Locale.ROOT))) {
            throw new RegraNegocioException("Formato de arquivo não suportado. Utilize PDF, PNG ou JPEG.");
        }
    }

    private byte[] lerBytes(MultipartFile arquivo) {
        try {
            return arquivo.getBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Falha ao ler o arquivo enviado", e);
        }
    }

    private Usuario buscarAluno(String email) {
        return usuarioRepository.findByEmail(email)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado: " + email));
    }
}
