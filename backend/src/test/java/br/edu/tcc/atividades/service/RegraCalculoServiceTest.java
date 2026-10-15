package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.StatusPreliminarSugestao;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.dto.response.SugestaoAproveitamentoResponse;
import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.exception.RegraNegocioException;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.service.strategy.RegraPadraoAproveitamentoStrategy;

class RegraCalculoServiceTest {

    private static final Long ALUNO_ID = 1L;
    private static final Long CATEGORIA_ID = 10L;

    private CategoriaAtividadeRepository categoriaAtividadeRepository;
    private UsuarioRepository usuarioRepository;
    private ProtocoloRepository protocoloRepository;
    private RegraCalculoService regraCalculoService;

    @BeforeEach
    void setUp() {
        categoriaAtividadeRepository = mock(CategoriaAtividadeRepository.class);
        usuarioRepository = mock(UsuarioRepository.class);
        protocoloRepository = mock(ProtocoloRepository.class);
        regraCalculoService = new RegraCalculoService(
            categoriaAtividadeRepository, usuarioRepository, protocoloRepository, new RegraPadraoAproveitamentoStrategy());
    }

    @Test
    void calcular_deveSugerirAprovacaoQuandoAproveitamentoFicaAbaixoDoTetoEDoCurricular() {
        mockarCategoria(categoria(100, "50.00", true));
        mockarAluno(aluno(200));
        mockarAcumulados(BigDecimal.ZERO, BigDecimal.ZERO);

        SugestaoAproveitamentoResponse resposta = regraCalculoService.calcular(ALUNO_ID, CATEGORIA_ID, 20);

        assertThat(resposta.statusPreliminar()).isEqualTo(StatusPreliminarSugestao.SUGERIDO_APROVADO);
        assertThat(resposta.horasAproveitaveisSugeridas()).isEqualByComparingTo("10.00");
        assertThat(resposta.saldoRestanteCategoria()).isEqualByComparingTo("90.00");
        assertThat(resposta.saldoRestanteCurso()).isEqualByComparingTo("190.00");
    }

    @Test
    void calcular_deveSugerirAprovacaoAoAtingirExatamenteOTetoDaCategoria() {
        mockarCategoria(categoria(100, "50.00", true));
        mockarAluno(aluno(200));
        mockarAcumulados(BigDecimal.valueOf(90), BigDecimal.valueOf(90));

        SugestaoAproveitamentoResponse resposta = regraCalculoService.calcular(ALUNO_ID, CATEGORIA_ID, 100);

        assertThat(resposta.statusPreliminar()).isEqualTo(StatusPreliminarSugestao.SUGERIDO_APROVADO);
        assertThat(resposta.horasAproveitaveisSugeridas()).isEqualByComparingTo("10.00");
        assertThat(resposta.saldoRestanteCategoria()).isEqualByComparingTo("0.00");
    }

    @Test
    void calcular_deveSinalizarTetoDaCategoriaExcedidoQuandoJaEstaZerado() {
        mockarCategoria(categoria(100, "50.00", true));
        mockarAluno(aluno(200));
        mockarAcumulados(BigDecimal.valueOf(100), BigDecimal.valueOf(100));

        SugestaoAproveitamentoResponse resposta = regraCalculoService.calcular(ALUNO_ID, CATEGORIA_ID, 20);

        assertThat(resposta.statusPreliminar()).isEqualTo(StatusPreliminarSugestao.TETO_CATEGORIA_EXCEDIDO);
        assertThat(resposta.horasAproveitaveisSugeridas()).isEqualByComparingTo("0.00");
    }

    @Test
    void calcular_categoriaSemTetoNaoDeveLimitarNemSinalizarTetoExcedido() {
        mockarCategoria(categoria(null, "50.00", true));
        mockarAluno(aluno(200));
        mockarAcumulados(BigDecimal.valueOf(150), BigDecimal.valueOf(150));

        SugestaoAproveitamentoResponse resposta = regraCalculoService.calcular(ALUNO_ID, CATEGORIA_ID, 20);

        assertThat(resposta.statusPreliminar()).isEqualTo(StatusPreliminarSugestao.SUGERIDO_APROVADO);
        assertThat(resposta.horasAproveitaveisSugeridas()).isEqualByComparingTo("10");
        assertThat(resposta.saldoRestanteCategoria()).isNull();
        assertThat(resposta.saldoRestanteCurso()).isEqualByComparingTo("40");
    }

    @Test
    void calcular_categoriaSemTetoDeveRespeitarSaldoDaCargaCurricular() {
        mockarCategoria(categoria(null, "50.00", true));
        mockarAluno(aluno(200));
        mockarAcumulados(BigDecimal.valueOf(195), BigDecimal.valueOf(195));

        SugestaoAproveitamentoResponse resposta = regraCalculoService.calcular(ALUNO_ID, CATEGORIA_ID, 20);

        assertThat(resposta.statusPreliminar()).isEqualTo(StatusPreliminarSugestao.SUGERIDO_APROVADO);
        assertThat(resposta.horasAproveitaveisSugeridas()).isEqualByComparingTo("5");
        assertThat(resposta.saldoRestanteCategoria()).isNull();
        assertThat(resposta.saldoRestanteCurso()).isEqualByComparingTo("0");
    }

    @Test
    void calcular_categoriaSemTetoDeveSinalizarCargaCurricularAtingida() {
        mockarCategoria(categoria(null, "50.00", true));
        mockarAluno(aluno(200));
        mockarAcumulados(BigDecimal.valueOf(200), BigDecimal.valueOf(200));

        SugestaoAproveitamentoResponse resposta = regraCalculoService.calcular(ALUNO_ID, CATEGORIA_ID, 20);

        assertThat(resposta.statusPreliminar()).isEqualTo(StatusPreliminarSugestao.CARGA_CURRICULAR_ATINGIDA);
        assertThat(resposta.horasAproveitaveisSugeridas()).isEqualByComparingTo("0");
    }

    @Test
    void calcular_deveLancarExcecaoParaCategoriaInativa() {
        mockarCategoria(categoria(100, "50.00", false));

        assertThatThrownBy(() -> regraCalculoService.calcular(ALUNO_ID, CATEGORIA_ID, 20))
            .isInstanceOf(RegraNegocioException.class)
            .hasMessageContaining("inativa");
    }

    @Test
    void calcular_deveSugerirAprovacaoAoCompletarExatamenteACargaCurricular() {
        mockarCategoria(categoria(300, "50.00", true));
        mockarAluno(aluno(200));
        mockarAcumulados(BigDecimal.ZERO, BigDecimal.valueOf(190));

        SugestaoAproveitamentoResponse resposta = regraCalculoService.calcular(ALUNO_ID, CATEGORIA_ID, 20);

        assertThat(resposta.statusPreliminar()).isEqualTo(StatusPreliminarSugestao.SUGERIDO_APROVADO);
        assertThat(resposta.horasAproveitaveisSugeridas()).isEqualByComparingTo("10.00");
        assertThat(resposta.saldoRestanteCurso()).isEqualByComparingTo("0.00");
    }

    @Test
    void calcular_deveSinalizarCargaCurricularAtingidaQuandoJaNoLimiteAntesDaSubmissao() {
        mockarCategoria(categoria(300, "50.00", true));
        mockarAluno(aluno(200));
        mockarAcumulados(BigDecimal.ZERO, BigDecimal.valueOf(200));

        SugestaoAproveitamentoResponse resposta = regraCalculoService.calcular(ALUNO_ID, CATEGORIA_ID, 20);

        assertThat(resposta.statusPreliminar()).isEqualTo(StatusPreliminarSugestao.CARGA_CURRICULAR_ATINGIDA);
        assertThat(resposta.horasAproveitaveisSugeridas()).isEqualByComparingTo("0.00");
    }

    @Test
    void calcular_deveSinalizarAbaixoDoMinimoExigidoParaCategoriaDeHorasFixas() {
        mockarCategoria(categoriaHorasFixas(30, 30, BigDecimal.valueOf(30)));
        mockarAluno(aluno(200));
        mockarAcumulados(BigDecimal.ZERO, BigDecimal.ZERO);

        SugestaoAproveitamentoResponse resposta = regraCalculoService.calcular(ALUNO_ID, CATEGORIA_ID, 20);

        assertThat(resposta.statusPreliminar()).isEqualTo(StatusPreliminarSugestao.ABAIXO_DO_MINIMO_EXIGIDO);
        assertThat(resposta.horasAproveitaveisSugeridas()).isEqualByComparingTo("0.00");
    }

    @Test
    void calcular_deveAtribuirHorasFixasQuandoPisoAtingido() {
        mockarCategoria(categoriaHorasFixas(30, 30, BigDecimal.valueOf(30)));
        mockarAluno(aluno(200));
        mockarAcumulados(BigDecimal.ZERO, BigDecimal.ZERO);

        SugestaoAproveitamentoResponse resposta = regraCalculoService.calcular(ALUNO_ID, CATEGORIA_ID, 30);

        assertThat(resposta.statusPreliminar()).isEqualTo(StatusPreliminarSugestao.SUGERIDO_APROVADO);
        assertThat(resposta.horasAproveitaveisSugeridas()).isEqualByComparingTo("30.00");
    }

    @Test
    void calcular_deveLancarExcecaoQuandoCategoriaNaoExiste() {
        when(categoriaAtividadeRepository.findById(CATEGORIA_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> regraCalculoService.calcular(ALUNO_ID, CATEGORIA_ID, 20))
            .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void calcular_deveLancarExcecaoQuandoAlunoNaoExiste() {
        mockarCategoria(categoria(100, "50.00", true));
        when(usuarioRepository.findById(ALUNO_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> regraCalculoService.calcular(ALUNO_ID, CATEGORIA_ID, 20))
            .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void calcular_deveLancarExcecaoQuandoAlunoNaoPossuiCursoVinculado() {
        mockarCategoria(categoria(100, "50.00", true));
        Usuario alunoSemCurso = Usuario.builder()
            .id(ALUNO_ID)
            .nome("Aluno Sem Curso")
            .email("semcurso@teste.com")
            .senhaHash("hash")
            .role(Role.ROLE_ALUNO)
            .curso(null)
            .build();
        when(usuarioRepository.findById(ALUNO_ID)).thenReturn(Optional.of(alunoSemCurso));

        assertThatThrownBy(() -> regraCalculoService.calcular(ALUNO_ID, CATEGORIA_ID, 20))
            .isInstanceOf(RegraNegocioException.class)
            .hasMessageContaining("curso");
    }

    private void mockarCategoria(CategoriaAtividade categoria) {
        when(categoriaAtividadeRepository.findById(CATEGORIA_ID)).thenReturn(Optional.of(categoria));
    }

    private void mockarAluno(Usuario aluno) {
        when(usuarioRepository.findById(ALUNO_ID)).thenReturn(Optional.of(aluno));
    }

    private void mockarAcumulados(BigDecimal acumuladoCategoria, BigDecimal acumuladoCurso) {
        when(protocoloRepository.somarHorasAprovadasPorCategoria(eq(ALUNO_ID), eq(CATEGORIA_ID), eq(StatusProtocolo.APROVADO)))
            .thenReturn(acumuladoCategoria);
        when(protocoloRepository.somarHorasAprovadasPorAluno(eq(ALUNO_ID), eq(StatusProtocolo.APROVADO)))
            .thenReturn(acumuladoCurso);
    }

    private CategoriaAtividade categoria(Integer tetoHoras, String percentual, boolean ativa) {
        return CategoriaAtividade.builder()
            .id(CATEGORIA_ID)
            .nome("Monitoria")
            .tetoHoras(tetoHoras)
            .eixoAcademico(EixoAcademico.EXTENSAO)
            .modoCalculo(ModoCalculoCategoria.PERCENTUAL)
            .percentualAproveitamento(new BigDecimal(percentual))
            .ativa(ativa)
            .build();
    }

    private CategoriaAtividade categoriaHorasFixas(Integer tetoHoras, int horasMinimas, BigDecimal horasFixas) {
        return CategoriaAtividade.builder()
            .id(CATEGORIA_ID)
            .nome("Monitoria Acadêmica")
            .tetoHoras(tetoHoras)
            .eixoAcademico(EixoAcademico.ENSINO)
            .modoCalculo(ModoCalculoCategoria.HORAS_FIXAS)
            .horasFixasPorComprovante(horasFixas)
            .horasMinimasComprovante(horasMinimas)
            .ativa(true)
            .build();
    }

    private Usuario aluno(int cargaHorariaComplementarExigida) {
        Curso curso = Curso.builder()
            .id(5L)
            .nome("Ciência da Computação")
            .cargaHorariaComplementarExigida(cargaHorariaComplementarExigida)
            .build();

        return Usuario.builder()
            .id(ALUNO_ID)
            .nome("Joao da Silva")
            .email("joao@teste.com")
            .senhaHash("hash")
            .role(Role.ROLE_ALUNO)
            .curso(curso)
            .build();
    }
}
