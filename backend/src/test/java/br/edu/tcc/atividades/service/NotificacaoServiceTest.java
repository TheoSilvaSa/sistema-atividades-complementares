package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Limit;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Notificacao;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.MotivoRevisao;
import br.edu.tcc.atividades.domain.enums.StatusPreliminarSugestao;
import br.edu.tcc.atividades.domain.enums.TipoNotificacao;
import br.edu.tcc.atividades.dto.response.NotificacaoResponse;
import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.repository.NotificacaoRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;

class NotificacaoServiceTest {

    private static final String EMAIL_ALUNO = "aluno@teste.com";

    private NotificacaoRepository notificacaoRepository;
    private UsuarioRepository usuarioRepository;
    private NotificacaoService notificacaoService;
    private Usuario aluno;

    @BeforeEach
    void setUp() {
        notificacaoRepository = mock(NotificacaoRepository.class);
        usuarioRepository = mock(UsuarioRepository.class);
        notificacaoService = new NotificacaoService(notificacaoRepository, usuarioRepository);

        aluno = Usuario.builder().id(1L).nome("Ana Souza").email(EMAIL_ALUNO).build();
        when(usuarioRepository.findByEmail(EMAIL_ALUNO)).thenReturn(Optional.of(aluno));
    }

    @Test
    void notificarRevisaoNecessaria_deveGravarMensagemGenericaParaAluno() {
        Protocolo protocolo = protocolo(MotivoRevisao.BAIXA_CONFIANCA_OCR);

        notificacaoService.notificarRevisaoNecessaria(protocolo);

        Notificacao salva = capturarNotificacaoSalva();
        assertThat(salva.getUsuario()).isSameAs(aluno);
        assertThat(salva.getProtocolo()).isSameAs(protocolo);
        assertThat(salva.getTipo()).isEqualTo(TipoNotificacao.REVISAO_NECESSARIA);
        assertThat(salva.getTitulo()).isEqualTo("Certificado em análise manual");
        assertThat(salva.getMensagem())
            .isEqualTo("Seu certificado da categoria Monitoria será analisado manualmente pela coordenação.");
        assertThat(salva.isLida()).isFalse();
    }

    @Test
    void notificarRevisaoNecessaria_deveInformarDivergenciaDeNomeQuandoForEsseOMotivo() {
        notificacaoService.notificarRevisaoNecessaria(protocolo(MotivoRevisao.DIVERGENCIA_DADOS_ALUNO));

        assertThat(capturarNotificacaoSalva().getMensagem()).isEqualTo(
            "O nome que consta no seu certificado da categoria Monitoria não confere com o seu cadastro. "
                + "A coordenação vai verificar o documento.");
    }

    @Test
    void notificarAprovacao_deveInformarHorasAproveitadasSemCasasDecimais() {
        Protocolo protocolo = protocolo(null);
        protocolo.setCargaHorariaAproveitada(new BigDecimal("12.00"));

        notificacaoService.notificarAprovacao(protocolo, StatusPreliminarSugestao.SUGERIDO_APROVADO);

        Notificacao salva = capturarNotificacaoSalva();
        assertThat(salva.getTipo()).isEqualTo(TipoNotificacao.APROVADO);
        assertThat(salva.getTitulo()).isEqualTo("Certificado aprovado");
        assertThat(salva.getMensagem()).isEqualTo("Seu certificado da categoria Monitoria foi aprovado com 12 h aproveitadas.");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "CARGA_CURRICULAR_ATINGIDA|Seu certificado da categoria Monitoria foi registrado. Você já completou a carga horária exigida, então ele não gerou horas adicionais.",
        "TETO_CATEGORIA_EXCEDIDO|Seu certificado da categoria Monitoria foi registrado, mas o limite de horas dessa categoria já foi atingido, então ele não gerou horas adicionais.",
        "ABAIXO_DO_MINIMO_EXIGIDO|Seu certificado da categoria Monitoria foi registrado, mas a carga horária está abaixo do mínimo exigido para essa categoria."
    })
    void notificarAprovacao_comZeroHoras_deveUsarMotivoCalculadoPeloMotor(StatusPreliminarSugestao status, String mensagemEsperada) {
        Protocolo protocolo = protocolo(null);
        protocolo.setCargaHorariaAproveitada(BigDecimal.ZERO);

        notificacaoService.notificarAprovacao(protocolo, status);

        assertThat(capturarNotificacaoSalva().getMensagem()).isEqualTo(mensagemEsperada);
    }

    @Test
    void notificarAprovacao_comZeroHorasESugeridoAprovado_deveUsarMensagemPadrao() {
        Protocolo protocolo = protocolo(null);
        protocolo.setCargaHorariaAproveitada(BigDecimal.ZERO);

        notificacaoService.notificarAprovacao(protocolo, StatusPreliminarSugestao.SUGERIDO_APROVADO);

        assertThat(capturarNotificacaoSalva().getMensagem())
            .isEqualTo("Seu certificado da categoria Monitoria foi aprovado com 0 h aproveitadas.");
    }

    @Test
    void notificarRejeicao_deveIncluirJustificativaDaCoordenacao() {
        Protocolo protocolo = protocolo(null);
        protocolo.setJustificativaDecisao("Documento ilegível");

        notificacaoService.notificarRejeicao(protocolo);

        Notificacao salva = capturarNotificacaoSalva();
        assertThat(salva.getTipo()).isEqualTo(TipoNotificacao.REJEITADO);
        assertThat(salva.getTitulo()).isEqualTo("Certificado rejeitado");
        assertThat(salva.getMensagem())
            .isEqualTo("Seu certificado da categoria Monitoria foi rejeitado. Justificativa: Documento ilegível");
    }

    @Test
    void listarRecentes_deveConsultarApenasNotificacoesDoAlunoRespeitandoLimite() {
        Notificacao notificacao = Notificacao.builder()
            .id(7L).usuario(aluno).protocolo(protocolo(null)).tipo(TipoNotificacao.APROVADO)
            .titulo("Certificado aprovado").mensagem("mensagem").dataCriacao(Instant.now()).build();
        when(notificacaoRepository.findByUsuarioIdOrderByDataCriacaoDescIdDesc(1L, Limit.of(10)))
            .thenReturn(List.of(notificacao));

        List<NotificacaoResponse> resultado = notificacaoService.listarRecentes(EMAIL_ALUNO, 10);

        assertThat(resultado).singleElement().satisfies(item -> {
            assertThat(item.id()).isEqualTo(7L);
            assertThat(item.protocoloId()).isEqualTo(10L);
            assertThat(item.lida()).isFalse();
        });
    }

    @Test
    void contarNaoLidas_deveRetornarContagemDoAluno() {
        when(notificacaoRepository.countByUsuarioIdAndLidaFalse(1L)).thenReturn(3L);

        assertThat(notificacaoService.contarNaoLidas(EMAIL_ALUNO).naoLidas()).isEqualTo(3L);
    }

    @Test
    void marcarComoLida_deveRegistrarDataDeLeitura() {
        Notificacao notificacao = Notificacao.builder().id(7L).usuario(aluno).build();
        when(notificacaoRepository.findByIdAndUsuarioId(7L, 1L)).thenReturn(Optional.of(notificacao));

        notificacaoService.marcarComoLida(7L, EMAIL_ALUNO);

        assertThat(notificacao.isLida()).isTrue();
        assertThat(notificacao.getDataLeitura()).isNotNull();
    }

    @Test
    void marcarComoLida_naoDeveAlterarDataDeLeituraQuandoJaLida() {
        Instant leituraOriginal = Instant.parse("2026-01-01T10:00:00Z");
        Notificacao notificacao = Notificacao.builder().id(7L).usuario(aluno).lida(true).dataLeitura(leituraOriginal).build();
        when(notificacaoRepository.findByIdAndUsuarioId(7L, 1L)).thenReturn(Optional.of(notificacao));

        notificacaoService.marcarComoLida(7L, EMAIL_ALUNO);

        assertThat(notificacao.getDataLeitura()).isEqualTo(leituraOriginal);
    }

    @Test
    void marcarComoLida_deveLancarNaoEncontradoQuandoNotificacaoNaoPertenceAoAluno() {
        when(notificacaoRepository.findByIdAndUsuarioId(99L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> notificacaoService.marcarComoLida(99L, EMAIL_ALUNO))
            .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void marcarTodasComoLidas_deveAtualizarApenasNotificacoesDoAluno() {
        when(notificacaoRepository.marcarTodasComoLidas(eq(1L), any())).thenReturn(4);

        assertThat(notificacaoService.marcarTodasComoLidas(EMAIL_ALUNO).atualizadas()).isEqualTo(4);
        verify(notificacaoRepository).marcarTodasComoLidas(eq(1L), any());
    }

    private Protocolo protocolo(MotivoRevisao motivo) {
        return Protocolo.builder()
            .id(10L)
            .aluno(aluno)
            .categoria(CategoriaAtividade.builder().id(4L).nome("Monitoria").build())
            .motivoRevisao(motivo)
            .build();
    }

    private Notificacao capturarNotificacaoSalva() {
        ArgumentCaptor<Notificacao> captor = ArgumentCaptor.forClass(Notificacao.class);
        verify(notificacaoRepository).save(captor.capture());
        return captor.getValue();
    }
}
