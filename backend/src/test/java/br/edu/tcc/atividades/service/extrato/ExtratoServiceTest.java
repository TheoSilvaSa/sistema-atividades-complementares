package br.edu.tcc.atividades.service.extrato;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoUsuario;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.SituacaoAluno;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.repository.projection.HorasPorCategoriaEixo;
import br.edu.tcc.atividades.service.LogUsuarioService;

@ExtendWith(MockitoExtension.class)
class ExtratoServiceTest {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final Instant AGORA = Instant.parse("2026-10-06T15:30:00Z");
    private static final String EMAIL_COORDENADOR = "coordenacao@teste.com";
    private static final String IP = "200.10.20.30";

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private ProtocoloRepository protocoloRepository;

    @Mock
    private ExtratoPdfGenerator extratoPdfGenerator;

    @Mock
    private ExtratoCsvGenerator extratoCsvGenerator;

    @Mock
    private LogUsuarioService logUsuarioService;

    private ExtratoService extratoService;
    private CategoriaAtividade categoriaExtensao;
    private Usuario coordenador;

    @BeforeEach
    void setUp() {
        extratoService = new ExtratoService(usuarioRepository, protocoloRepository, extratoPdfGenerator,
            extratoCsvGenerator, Clock.fixed(AGORA, FUSO), logUsuarioService);
        categoriaExtensao = CategoriaAtividade.builder().id(10L).nome("Projeto de extensão")
            .eixoAcademico(EixoAcademico.EXTENSAO).tetoHoras(80).build();
        coordenador = Usuario.builder().id(99L).nome("Coordenadora Maria").role(Role.ROLE_COORDENADOR).build();
    }

    @Test
    void montar_deveCalcularResumoEixosCategoriasECertificados() {
        Usuario aluno = aluno(1L, "Théo Silva", "2024001", 200);
        when(protocoloRepository.somarHorasAprovadasPorAluno(1L, StatusProtocolo.APROVADO))
            .thenReturn(new BigDecimal("125.00"));
        when(protocoloRepository.somarHorasAprovadasPorCategoriaEEixo(1L, StatusProtocolo.APROVADO)).thenReturn(List.of(
            new HorasPorCategoriaEixo("Monitoria", EixoAcademico.ENSINO, new BigDecimal("60.00"), 80),
            new HorasPorCategoriaEixo("Projeto de extensão", EixoAcademico.EXTENSAO, new BigDecimal("40.00"), 80),
            new HorasPorCategoriaEixo("Visita técnica", EixoAcademico.EXTENSAO, new BigDecimal("25.00"), 40)));
        when(protocoloRepository.listarParaExtrato(1L)).thenReturn(List.of(
            protocolo(StatusProtocolo.APROVADO, new BigDecimal("40.00"), coordenador, null,
                Instant.parse("2026-03-10T02:00:00Z")),
            protocolo(StatusProtocolo.REJEITADO, new BigDecimal("30.00"), coordenador, "Certificado ilegível",
                Instant.parse("2026-04-01T13:00:00Z")),
            protocolo(StatusProtocolo.AGUARDANDO_AUDITORIA, null, null, null, Instant.parse("2026-05-01T13:00:00Z"))));

        ExtratoAluno extrato = extratoService.montar(aluno);

        assertThat(extrato.nome()).isEqualTo("Théo Silva");
        assertThat(extrato.matricula()).isEqualTo("2024001");
        assertThat(extrato.cursoNome()).isEqualTo("Análise e Desenvolvimento de Sistemas");
        assertThat(extrato.cargaHorariaExigida()).isEqualTo(200);
        assertThat(extrato.horasAprovadas()).isEqualByComparingTo("125");
        assertThat(extrato.saldo()).isEqualByComparingTo("75");
        assertThat(extrato.percentualConcluido()).isEqualByComparingTo("62");
        assertThat(extrato.situacao()).isEqualTo(SituacaoAluno.PENDENTE);
        assertThat(extrato.emitidoEm()).isEqualTo(LocalDateTime.of(2026, 10, 6, 12, 30));

        assertThat(extrato.horasPorEixo()).extracting(ExtratoAluno.HorasEixo::eixo)
            .containsExactly(EixoAcademico.ENSINO, EixoAcademico.PESQUISA, EixoAcademico.EXTENSAO);
        assertThat(extrato.horasPorEixo()).extracting(linha -> linha.horas().intValueExact())
            .containsExactly(60, 0, 65);
        assertThat(extrato.horasPorCategoria()).hasSize(3);

        assertThat(extrato.certificados()).hasSize(3);
        ExtratoAluno.Certificado aprovado = extrato.certificados().get(0);
        assertThat(aprovado.dataEnvio()).isEqualTo(LocalDateTime.of(2026, 3, 9, 23, 0));
        assertThat(aprovado.horasAproveitadas()).isEqualByComparingTo("40");
        assertThat(aprovado.avaliadorNome()).isEqualTo("Coordenadora Maria");
        assertThat(aprovado.categoriaNome()).isEqualTo("Projeto de extensão");
        assertThat(aprovado.eixo()).isEqualTo(EixoAcademico.EXTENSAO);
        ExtratoAluno.Certificado rejeitado = extrato.certificados().get(1);
        assertThat(rejeitado.horasAproveitadas()).isNull();
        assertThat(rejeitado.justificativa()).isEqualTo("Certificado ilegível");
        ExtratoAluno.Certificado pendente = extrato.certificados().get(2);
        assertThat(pendente.horasAproveitadas()).isNull();
        assertThat(pendente.avaliadorNome()).isNull();
    }

    @Test
    void montar_deveTruncarFracoesDeHora() {
        Usuario aluno = aluno(1L, "Aluno", "2024001", 200);
        when(protocoloRepository.somarHorasAprovadasPorAluno(1L, StatusProtocolo.APROVADO))
            .thenReturn(new BigDecimal("99.90"));
        when(protocoloRepository.somarHorasAprovadasPorCategoriaEEixo(1L, StatusProtocolo.APROVADO)).thenReturn(List.of(
            new HorasPorCategoriaEixo("Monitoria", EixoAcademico.ENSINO, new BigDecimal("99.90"), 120)));
        when(protocoloRepository.listarParaExtrato(1L)).thenReturn(List.of(
            protocolo(StatusProtocolo.APROVADO, new BigDecimal("99.90"), coordenador, null, AGORA)));

        ExtratoAluno extrato = extratoService.montar(aluno);

        assertThat(extrato.horasAprovadas()).isEqualByComparingTo("99");
        assertThat(extrato.saldo()).isEqualByComparingTo("101");
        assertThat(extrato.percentualConcluido()).isEqualByComparingTo("49");
        assertThat(extrato.horasPorCategoria().get(0).horas()).isEqualByComparingTo("99");
        assertThat(extrato.certificados().get(0).horasAproveitadas()).isEqualByComparingTo("99");
    }

    @Test
    void montar_deveManterTetoNuloParaCategoriaSemLimite() {
        Usuario aluno = aluno(1L, "Aluno", "2024001", 200);
        when(protocoloRepository.somarHorasAprovadasPorAluno(1L, StatusProtocolo.APROVADO))
            .thenReturn(new BigDecimal("20.00"));
        when(protocoloRepository.somarHorasAprovadasPorCategoriaEEixo(1L, StatusProtocolo.APROVADO)).thenReturn(List.of(
            new HorasPorCategoriaEixo("Seminários na Fatesg", EixoAcademico.ENSINO, new BigDecimal("20.00"), null)));
        when(protocoloRepository.listarParaExtrato(1L)).thenReturn(List.of());

        ExtratoAluno extrato = extratoService.montar(aluno);

        assertThat(extrato.horasPorCategoria()).singleElement()
            .satisfies(linha -> assertThat(linha.tetoHoras()).isNull());
    }

    @Test
    void montar_naoDeveGerarSaldoNegativoQuandoAlunoUltrapassaACarga() {
        Usuario aluno = aluno(1L, "Aluno", "2024001", 100);
        when(protocoloRepository.somarHorasAprovadasPorAluno(1L, StatusProtocolo.APROVADO))
            .thenReturn(new BigDecimal("130.00"));
        when(protocoloRepository.somarHorasAprovadasPorCategoriaEEixo(1L, StatusProtocolo.APROVADO)).thenReturn(List.of());
        when(protocoloRepository.listarParaExtrato(1L)).thenReturn(List.of());

        ExtratoAluno extrato = extratoService.montar(aluno);

        assertThat(extrato.saldo()).isEqualByComparingTo("0");
        assertThat(extrato.situacao()).isEqualTo(SituacaoAluno.APTO);
        assertThat(extrato.horasPorEixo()).allSatisfy(linha -> assertThat(linha.horas()).isEqualByComparingTo("0"));
    }

    @Test
    void montar_deveGerarExtratoDeAlunoSemCurso() {
        Usuario aluno = Usuario.builder().id(2L).nome("Sem Curso").matricula("2024002").role(Role.ROLE_ALUNO).build();
        when(protocoloRepository.somarHorasAprovadasPorAluno(2L, StatusProtocolo.APROVADO)).thenReturn(null);
        when(protocoloRepository.somarHorasAprovadasPorCategoriaEEixo(2L, StatusProtocolo.APROVADO)).thenReturn(List.of());
        when(protocoloRepository.listarParaExtrato(2L)).thenReturn(List.of());

        ExtratoAluno extrato = extratoService.montar(aluno);

        assertThat(extrato.cursoNome()).isNull();
        assertThat(extrato.cargaHorariaExigida()).isNull();
        assertThat(extrato.horasAprovadas()).isEqualByComparingTo("0");
        assertThat(extrato.saldo()).isNull();
        assertThat(extrato.percentualConcluido()).isNull();
        assertThat(extrato.situacao()).isEqualTo(SituacaoAluno.PENDENTE);
    }

    @Test
    void exportarPdf_deveNomearOArquivoComMatriculaEDataDeEmissao() {
        Usuario aluno = aluno(1L, "Aluno", "2024/001 A", 200);
        prepararAlunoSemProtocolos(aluno);
        prepararCoordenador();
        when(extratoPdfGenerator.gerar(any())).thenReturn(new byte[] {1, 2, 3});

        ArquivoGerado arquivo = extratoService.exportarPdf(1L, EMAIL_COORDENADOR, IP);

        assertThat(arquivo.nomeArquivo()).isEqualTo("extrato-2024001A-20261006.pdf");
        assertThat(arquivo.conteudo()).containsExactly(1, 2, 3);
        verify(logUsuarioService).registrar(coordenador, aluno, AcaoUsuario.EXTRATO_PDF_BAIXADO, IP);
    }

    @Test
    void exportarPdf_deveUsarOIdQuandoAlunoNaoTemMatricula() {
        Usuario aluno = aluno(7L, "Aluno", null, 200);
        prepararAlunoSemProtocolos(aluno);
        prepararCoordenador();
        when(extratoPdfGenerator.gerar(any())).thenReturn(new byte[0]);

        assertThat(extratoService.exportarPdf(7L, EMAIL_COORDENADOR, IP).nomeArquivo()).isEqualTo("extrato-aluno-7-20261006.pdf");
    }

    @Test
    void exportarPdf_deveLancarNaoEncontradoParaIdQueNaoEDeAluno() {
        when(usuarioRepository.findAlunoComCursoById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> extratoService.exportarPdf(99L, EMAIL_COORDENADOR, IP))
            .isInstanceOf(RecursoNaoEncontradoException.class);
        verifyNoInteractions(logUsuarioService);
    }

    @Test
    void exportarPdfDoAluno_deveLancarNaoEncontradoParaEmailDesconhecido() {
        when(usuarioRepository.findByEmail("x@teste.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> extratoService.exportarPdfDoAluno("x@teste.com"))
            .isInstanceOf(RecursoNaoEncontradoException.class);
        verifyNoInteractions(logUsuarioService);
    }

    @Test
    void exportarCsv_deveGerarCsvComMesmoPadraoDeNomeDoPdf() {
        Usuario aluno = aluno(1L, "Aluno", "2024/001 A", 200);
        prepararAlunoSemProtocolos(aluno);
        prepararCoordenador();
        when(extratoCsvGenerator.gerar(any())).thenReturn(new byte[] {4, 5});

        ArquivoGerado arquivo = extratoService.exportarCsv(1L, EMAIL_COORDENADOR, IP);

        assertThat(arquivo.nomeArquivo()).isEqualTo("extrato-2024001A-20261006.csv");
        assertThat(arquivo.conteudo()).containsExactly(4, 5);
        verifyNoInteractions(extratoPdfGenerator);
        verify(logUsuarioService).registrar(coordenador, aluno, AcaoUsuario.EXTRATO_CSV_BAIXADO, IP);
    }

    @Test
    void exportarCsv_deveUsarOIdQuandoAlunoNaoTemMatricula() {
        Usuario aluno = aluno(7L, "Aluno", null, 200);
        prepararAlunoSemProtocolos(aluno);
        prepararCoordenador();
        when(extratoCsvGenerator.gerar(any())).thenReturn(new byte[0]);

        assertThat(extratoService.exportarCsv(7L, EMAIL_COORDENADOR, IP).nomeArquivo()).isEqualTo("extrato-aluno-7-20261006.csv");
    }

    @Test
    void exportarCsv_deveLancarNaoEncontradoParaIdQueNaoEDeAluno() {
        when(usuarioRepository.findAlunoComCursoById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> extratoService.exportarCsv(99L, EMAIL_COORDENADOR, IP))
            .isInstanceOf(RecursoNaoEncontradoException.class);
        verifyNoInteractions(logUsuarioService);
    }

    @Test
    void exportarCsv_comCoordenadorInexistente_deveLancarNaoEncontradoSemRegistrarLog() {
        Usuario aluno = aluno(1L, "Aluno", "2024001", 200);
        when(usuarioRepository.findAlunoComCursoById(1L)).thenReturn(Optional.of(aluno));
        when(usuarioRepository.findByEmail(EMAIL_COORDENADOR)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> extratoService.exportarCsv(1L, EMAIL_COORDENADOR, IP))
            .isInstanceOf(RecursoNaoEncontradoException.class);
        verifyNoInteractions(logUsuarioService, extratoCsvGenerator);
    }

    @Test
    void exportarCsvDoAluno_deveGerarOExtratoDoAlunoDoEmail() {
        Usuario aluno = aluno(3L, "Aluno", "2024003", 200);
        when(usuarioRepository.findByEmail("aluno@teste.com")).thenReturn(Optional.of(aluno));
        prepararAlunoSemProtocolos(aluno);
        when(extratoCsvGenerator.gerar(any())).thenReturn(new byte[0]);

        assertThat(extratoService.exportarCsvDoAluno("aluno@teste.com").nomeArquivo())
            .isEqualTo("extrato-2024003-20261006.csv");
        verifyNoInteractions(logUsuarioService);
    }

    @Test
    void exportarCsvDoAluno_deveLancarNaoEncontradoParaEmailDesconhecido() {
        when(usuarioRepository.findByEmail("x@teste.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> extratoService.exportarCsvDoAluno("x@teste.com"))
            .isInstanceOf(RecursoNaoEncontradoException.class);
        verifyNoInteractions(logUsuarioService);
    }

    private void prepararCoordenador() {
        when(usuarioRepository.findByEmail(EMAIL_COORDENADOR)).thenReturn(Optional.of(coordenador));
    }

    private void prepararAlunoSemProtocolos(Usuario aluno) {
        when(usuarioRepository.findAlunoComCursoById(aluno.getId())).thenReturn(Optional.of(aluno));
        when(protocoloRepository.somarHorasAprovadasPorAluno(aluno.getId(), StatusProtocolo.APROVADO))
            .thenReturn(BigDecimal.ZERO);
        when(protocoloRepository.somarHorasAprovadasPorCategoriaEEixo(aluno.getId(), StatusProtocolo.APROVADO))
            .thenReturn(List.of());
        when(protocoloRepository.listarParaExtrato(aluno.getId())).thenReturn(List.of());
    }

    private Usuario aluno(Long id, String nome, String matricula, Integer cargaExigida) {
        Curso curso = Curso.builder().id(1L).nome("Análise e Desenvolvimento de Sistemas")
            .cargaHorariaComplementarExigida(cargaExigida).build();
        return Usuario.builder().id(id).nome(nome).matricula(matricula).role(Role.ROLE_ALUNO).curso(curso).build();
    }

    private Protocolo protocolo(StatusProtocolo status, BigDecimal horas, Usuario avaliador, String justificativa,
                                Instant dataEnvio) {
        return Protocolo.builder()
            .categoria(categoriaExtensao)
            .status(status)
            .cargaHorariaAproveitada(horas)
            .avaliadoPor(avaliador)
            .justificativaDecisao(justificativa)
            .dataEnvio(dataEnvio)
            .build();
    }
}
