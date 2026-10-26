package br.edu.tcc.atividades.service.extrato;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoUsuario;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.SituacaoAluno;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.service.LogUsuarioService;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ExtratoService {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private final UsuarioRepository usuarioRepository;
    private final ProtocoloRepository protocoloRepository;
    private final ExtratoPdfGenerator extratoPdfGenerator;
    private final ExtratoCsvGenerator extratoCsvGenerator;
    private final Clock clock;
    private final LogUsuarioService logUsuarioService;

    /** Download pela coordenação: o log entra na mesma transação e, se falhar, o arquivo não é entregue. */
    @Transactional
    public ArquivoGerado exportarPdf(Long alunoId, String emailCoordenador, String ipOrigem) {
        return exportarParaCoordenacao(alunoId, emailCoordenador, ipOrigem, AcaoUsuario.EXTRATO_PDF_BAIXADO,
            extratoPdfGenerator::gerar, "pdf");
    }

    @Transactional(readOnly = true)
    public ArquivoGerado exportarPdfDoAluno(String emailAluno) {
        return exportar(buscarAluno(idDoAluno(emailAluno)), extratoPdfGenerator::gerar, "pdf");
    }

    @Transactional
    public ArquivoGerado exportarCsv(Long alunoId, String emailCoordenador, String ipOrigem) {
        return exportarParaCoordenacao(alunoId, emailCoordenador, ipOrigem, AcaoUsuario.EXTRATO_CSV_BAIXADO,
            extratoCsvGenerator::gerar, "csv");
    }

    @Transactional(readOnly = true)
    public ArquivoGerado exportarCsvDoAluno(String emailAluno) {
        return exportar(buscarAluno(idDoAluno(emailAluno)), extratoCsvGenerator::gerar, "csv");
    }

    private ArquivoGerado exportarParaCoordenacao(Long alunoId, String emailCoordenador, String ipOrigem, AcaoUsuario acao,
                                                  Function<ExtratoAluno, byte[]> gerador, String extensao) {
        Usuario aluno = buscarAluno(alunoId);
        Usuario coordenador = usuarioRepository.findByEmail(emailCoordenador)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado: " + emailCoordenador));
        logUsuarioService.registrar(coordenador, aluno, acao, ipOrigem);
        return exportar(aluno, gerador, extensao);
    }

    private ArquivoGerado exportar(Usuario aluno, Function<ExtratoAluno, byte[]> gerador, String extensao) {
        ExtratoAluno extrato = montar(aluno);
        return new ArquivoGerado(nomeArquivo(aluno, extrato.emitidoEm(), extensao), gerador.apply(extrato));
    }

    private Usuario buscarAluno(Long alunoId) {
        return usuarioRepository.findAlunoComCursoById(alunoId)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Aluno não encontrado: id=" + alunoId));
    }

    private Long idDoAluno(String emailAluno) {
        return usuarioRepository.findByEmail(emailAluno)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Aluno não encontrado: " + emailAluno))
            .getId();
    }

    ExtratoAluno montar(Usuario aluno) {
        Integer cargaHorariaExigida = aluno.getCurso() != null ? aluno.getCurso().getCargaHorariaComplementarExigida() : null;
        boolean possuiCargaExigida = cargaHorariaExigida != null && cargaHorariaExigida > 0;

        BigDecimal horasAprovadas = truncar(Objects.requireNonNullElse(
            protocoloRepository.somarHorasAprovadasPorAluno(aluno.getId(), StatusProtocolo.APROVADO), BigDecimal.ZERO));

        List<ExtratoAluno.HorasCategoria> horasPorCategoria = protocoloRepository
            .somarHorasAprovadasPorCategoriaEEixo(aluno.getId(), StatusProtocolo.APROVADO).stream()
            .map(linha -> new ExtratoAluno.HorasCategoria(
                linha.categoriaNome(), linha.eixoAcademico(), truncar(linha.horasAprovadas()), linha.tetoHoras()))
            .toList();

        List<ExtratoAluno.HorasEixo> horasPorEixo = Arrays.stream(EixoAcademico.values())
            .map(eixo -> new ExtratoAluno.HorasEixo(eixo, horasPorCategoria.stream()
                .filter(linha -> linha.eixo() == eixo)
                .map(ExtratoAluno.HorasCategoria::horas)
                .reduce(BigDecimal.ZERO, BigDecimal::add)))
            .toList();

        List<ExtratoAluno.Certificado> certificados = protocoloRepository.listarParaExtrato(aluno.getId()).stream()
            .map(this::paraCertificado)
            .toList();

        BigDecimal saldo = possuiCargaExigida
            ? BigDecimal.valueOf(cargaHorariaExigida).subtract(horasAprovadas).max(BigDecimal.ZERO)
            : null;
        BigDecimal percentualConcluido = possuiCargaExigida
            ? horasAprovadas.multiply(CEM).divide(BigDecimal.valueOf(cargaHorariaExigida), 0, RoundingMode.FLOOR)
            : null;

        return new ExtratoAluno(
            aluno.getNome(),
            aluno.getMatricula(),
            aluno.getCurso() != null ? aluno.getCurso().getNome() : null,
            cargaHorariaExigida,
            horasAprovadas,
            saldo,
            percentualConcluido,
            SituacaoAluno.de(cargaHorariaExigida, horasAprovadas),
            horasPorEixo,
            horasPorCategoria,
            certificados,
            LocalDateTime.now(clock));
    }

    private ExtratoAluno.Certificado paraCertificado(Protocolo protocolo) {
        BigDecimal horasAproveitadas = protocolo.getStatus() == StatusProtocolo.APROVADO
            && protocolo.getCargaHorariaAproveitada() != null
            ? truncar(protocolo.getCargaHorariaAproveitada())
            : null;
        return new ExtratoAluno.Certificado(
            LocalDateTime.ofInstant(protocolo.getDataEnvio(), clock.getZone()),
            protocolo.getCategoria().getNome(),
            protocolo.getCategoria().getEixoAcademico(),
            protocolo.getStatus(),
            horasAproveitadas,
            protocolo.getAvaliadoPor() != null ? protocolo.getAvaliadoPor().getNome() : null,
            protocolo.getJustificativaDecisao());
    }

    private static String nomeArquivo(Usuario aluno, LocalDateTime emitidoEm, String extensao) {
        String matricula = aluno.getMatricula() != null ? aluno.getMatricula().replaceAll("[^A-Za-z0-9_-]", "") : "";
        String identificador = StringUtils.hasText(matricula) ? matricula : "aluno-" + aluno.getId();
        return "extrato-" + identificador + "-" + emitidoEm.format(DateTimeFormatter.BASIC_ISO_DATE) + "." + extensao;
    }

    private static BigDecimal truncar(BigDecimal valor) {
        return valor.setScale(0, RoundingMode.FLOOR);
    }
}
