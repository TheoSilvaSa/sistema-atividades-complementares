package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.SituacaoAluno;
import br.edu.tcc.atividades.dto.response.CategoriaProgressoResponse;
import br.edu.tcc.atividades.dto.response.DashboardAlunoResponse;
import br.edu.tcc.atividades.dto.response.HorasPorEixoResponse;
import br.edu.tcc.atividades.exception.RegraNegocioException;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.repository.projection.ProgressoCategoriaAluno;

class AlunoDashboardServiceTest {

    private static final String EMAIL = "aluno@teste.com";
    private static final Long ALUNO_ID = 1L;

    private UsuarioRepository usuarioRepository;
    private CategoriaAtividadeRepository categoriaAtividadeRepository;
    private AlunoDashboardService alunoDashboardService;

    @BeforeEach
    void setUp() {
        usuarioRepository = mock(UsuarioRepository.class);
        categoriaAtividadeRepository = mock(CategoriaAtividadeRepository.class);
        alunoDashboardService = new AlunoDashboardService(usuarioRepository, categoriaAtividadeRepository);
    }

    @Test
    void dashboard_alunoSemEnviosDeveTrazerTodasAsCategoriasZeradasEOsTresEixos() {
        mockarAluno(200);
        mockarProgresso(
            percentual(10L, "Projeto de extensão", EixoAcademico.EXTENSAO, 60, "0", 0),
            fixas(11L, "Monitoria Acadêmica", EixoAcademico.ENSINO, 30, "30", "0", 0));

        DashboardAlunoResponse resposta = alunoDashboardService.dashboard(EMAIL);

        assertThat(resposta.totalHorasAproveitadas()).isEqualByComparingTo("0");
        assertThat(resposta.percentualConcluido()).isEqualByComparingTo("0");
        assertThat(resposta.situacao()).isEqualTo(SituacaoAluno.PENDENTE);
        assertThat(resposta.horasPorEixo()).extracting(HorasPorEixoResponse::eixo)
            .containsExactly(EixoAcademico.ENSINO, EixoAcademico.PESQUISA, EixoAcademico.EXTENSAO);
        assertThat(resposta.horasPorEixo()).allSatisfy(eixo -> assertThat(eixo.horasAproveitadas()).isEqualByComparingTo("0"));
        assertThat(resposta.categorias()).extracting(CategoriaProgressoResponse::nome)
            .containsExactly("Monitoria Acadêmica", "Projeto de extensão");
        assertThat(resposta.categorias().get(1).horasRestantes()).isEqualByComparingTo("60");
        assertThat(resposta.categorias().get(1).limiteAtingido()).isFalse();
    }

    @Test
    void dashboard_deveSomarHorasPorEixoETruncarParaBaixo() {
        mockarAluno(200);
        mockarProgresso(
            percentual(10L, "Projeto de extensão", EixoAcademico.EXTENSAO, 60, "20.50", 0),
            percentual(12L, "Curso de extensão", EixoAcademico.EXTENSAO, 60, "10.75", 0),
            fixas(11L, "Monitoria Acadêmica", EixoAcademico.ENSINO, 30, "30", "30.00", 0));

        DashboardAlunoResponse resposta = alunoDashboardService.dashboard(EMAIL);

        assertThat(resposta.totalHorasAproveitadas()).isEqualByComparingTo("61");
        assertThat(resposta.percentualConcluido()).isEqualByComparingTo("30");
        assertThat(resposta.horasPorEixo()).extracting(eixo -> eixo.horasAproveitadas().intValue())
            .containsExactly(30, 0, 31);
        assertThat(resposta.categorias()).filteredOn(c -> c.nome().equals("Projeto de extensão"))
            .singleElement()
            .satisfies(c -> {
                assertThat(c.horasAproveitadas()).isEqualByComparingTo("20");
                assertThat(c.horasRestantes()).isEqualByComparingTo("40");
            });
    }

    @Test
    void dashboard_tetoAtingidoDeveMarcarLimiteENuncaDeixarSaldoNegativo() {
        mockarAluno(200);
        mockarProgresso(percentual(10L, "Visita Técnica", EixoAcademico.ENSINO, 20, "25.00", 0));

        CategoriaProgressoResponse categoria = alunoDashboardService.dashboard(EMAIL).categorias().get(0);

        assertThat(categoria.limiteAtingido()).isTrue();
        assertThat(categoria.horasRestantes()).isEqualByComparingTo("0");
    }

    @Test
    void dashboard_categoriaSemLimiteNaoTemSaldoNemLimiteAtingido() {
        mockarAluno(200);
        mockarProgresso(fixas(10L, "Participação em seminários/simpósios na Fatesg", EixoAcademico.ENSINO, null, "2", "500.00", 1));

        CategoriaProgressoResponse categoria = alunoDashboardService.dashboard(EMAIL).categorias().get(0);

        assertThat(categoria.tetoHoras()).isNull();
        assertThat(categoria.horasRestantes()).isNull();
        assertThat(categoria.limiteAtingido()).isFalse();
        assertThat(categoria.limiteComprovantes()).isNull();
        assertThat(categoria.emAnalise()).isEqualTo(1);
    }

    @Test
    void dashboard_limiteDeComprovantesSaiDoTetoDivididoPelasHorasFixas() {
        mockarAluno(200);
        mockarProgresso(
            fixas(10L, "Monitoria Acadêmica", EixoAcademico.ENSINO, 30, "30", "0", 0),
            fixas(11L, "Visita Técnica", EixoAcademico.ENSINO, 20, "2", "0", 0),
            fixas(12L, "Categoria não divisível", EixoAcademico.ENSINO, 20, "3", "0", 0),
            percentual(13L, "Curso de extensão", EixoAcademico.EXTENSAO, 60, "0", 0));

        List<CategoriaProgressoResponse> categorias = alunoDashboardService.dashboard(EMAIL).categorias();

        assertThat(categorias).extracting(CategoriaProgressoResponse::limiteComprovantes)
            .containsExactly(1, 10, null, null);
    }

    @Test
    void dashboard_deveFicarAptoAoAtingirACargaExigida() {
        mockarAluno(100);
        mockarProgresso(
            percentual(10L, "Projeto de extensão", EixoAcademico.EXTENSAO, null, "60.00", 0),
            percentual(11L, "Curso de extensão", EixoAcademico.EXTENSAO, null, "40.00", 0));

        DashboardAlunoResponse resposta = alunoDashboardService.dashboard(EMAIL);

        assertThat(resposta.situacao()).isEqualTo(SituacaoAluno.APTO);
        assertThat(resposta.percentualConcluido()).isEqualByComparingTo("100");
    }

    @Test
    void dashboard_cursoSemCargaDefinidaDeveFicarPendenteComPercentualZero() {
        mockarAluno(0);
        mockarProgresso(percentual(10L, "Projeto de extensão", EixoAcademico.EXTENSAO, null, "60.00", 0));

        DashboardAlunoResponse resposta = alunoDashboardService.dashboard(EMAIL);

        assertThat(resposta.situacao()).isEqualTo(SituacaoAluno.PENDENTE);
        assertThat(resposta.percentualConcluido()).isEqualByComparingTo("0");
    }

    @Test
    void dashboard_alunoSemCursoDeveSerRejeitado() {
        when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(Usuario.builder()
            .id(ALUNO_ID).nome("Sem Curso").email(EMAIL).role(Role.ROLE_ALUNO).build()));

        assertThatThrownBy(() -> alunoDashboardService.dashboard(EMAIL))
            .isInstanceOf(RegraNegocioException.class)
            .hasMessageContaining("não possui curso vinculado");
    }

    private void mockarAluno(int cargaExigida) {
        Curso curso = Curso.builder().nome("Curso").cargaHorariaComplementarExigida(cargaExigida).build();
        when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(Usuario.builder()
            .id(ALUNO_ID).nome("Aluno").email(EMAIL).role(Role.ROLE_ALUNO).curso(curso).build()));
    }

    private void mockarProgresso(ProgressoCategoriaAluno... progresso) {
        when(categoriaAtividadeRepository.listarProgressoDoAluno(ALUNO_ID)).thenReturn(List.of(progresso));
    }

    private static ProgressoCategoriaAluno percentual(Long id, String nome, EixoAcademico eixo, Integer teto,
                                                      String horas, long emAnalise) {
        return new ProgressoCategoriaAluno(id, nome, eixo, teto, ModoCalculoCategoria.PERCENTUAL, null, true,
            new BigDecimal(horas), emAnalise);
    }

    private static ProgressoCategoriaAluno fixas(Long id, String nome, EixoAcademico eixo, Integer teto,
                                                 String horasFixas, String horas, long emAnalise) {
        return new ProgressoCategoriaAluno(id, nome, eixo, teto, ModoCalculoCategoria.HORAS_FIXAS,
            new BigDecimal(horasFixas), true, new BigDecimal(horas), emAnalise);
    }
}
