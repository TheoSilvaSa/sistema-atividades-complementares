package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;

import br.edu.tcc.atividades.domain.entity.Documento;
import br.edu.tcc.atividades.repository.DocumentoRepository;

class ArquivamentoDocumentoListenerTest {

    private static final String KEY_ORIGEM = "a-processar/uuid.pdf";
    private static final String KEY_DESTINO = "processados/2026/2/1_hash.pdf";
    private static final DocumentoDecididoEvent EVENTO = new DocumentoDecididoEvent(5L, KEY_ORIGEM, 2L, 1L, "hash", "pdf");

    private S3Service s3Service;
    private DocumentoRepository documentoRepository;
    private PlatformTransactionManager transactionManager;
    private Documento documento;
    private ArquivamentoDocumentoListener listener;

    @BeforeEach
    void setUp() {
        s3Service = mock(S3Service.class);
        documentoRepository = mock(DocumentoRepository.class);
        transactionManager = mock(PlatformTransactionManager.class);
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

        documento = Documento.builder().id(5L).path(KEY_ORIGEM).build();
        when(documentoRepository.findById(5L)).thenReturn(Optional.of(documento));
        when(s3Service.copiarParaProcessados(KEY_ORIGEM, 2L, 1L, "hash", "pdf")).thenReturn(KEY_DESTINO);

        listener = new ArquivamentoDocumentoListener(s3Service, documentoRepository, transactionManager);
    }

    @Test
    void arquivar_deveCopiarGravarNovoPathEmTransacaoPropriaESoDepoisExcluirOrigem() {
        listener.arquivar(EVENTO);

        assertThat(documento.getPath()).isEqualTo(KEY_DESTINO);
        InOrder ordem = inOrder(s3Service, transactionManager);
        ordem.verify(s3Service).copiarParaProcessados(KEY_ORIGEM, 2L, 1L, "hash", "pdf");
        ordem.verify(transactionManager).getTransaction(argThat(definicao ->
            definicao.getPropagationBehavior() == TransactionDefinition.PROPAGATION_REQUIRES_NEW));
        ordem.verify(transactionManager).commit(any());
        ordem.verify(s3Service).excluir(KEY_ORIGEM);
    }

    @Test
    void arquivar_quandoCopiaFalha_deveManterPathAntigoENaoExcluirOrigem() {
        when(s3Service.copiarParaProcessados(any(), any(), any(), any(), any()))
            .thenThrow(new IllegalStateException("S3 indisponível"));

        assertThatCode(() -> listener.arquivar(EVENTO)).doesNotThrowAnyException();

        assertThat(documento.getPath()).isEqualTo(KEY_ORIGEM);
        verify(transactionManager, never()).getTransaction(any());
        verify(s3Service, never()).excluir(any());
    }

    @Test
    void arquivar_quandoGravacaoDoPathFalha_deveManterOrigemNoBucket() {
        when(documentoRepository.findById(5L)).thenThrow(new IllegalStateException("Banco indisponível"));

        assertThatCode(() -> listener.arquivar(EVENTO)).doesNotThrowAnyException();

        verify(transactionManager).rollback(any());
        verify(s3Service, never()).excluir(any());
    }

    @Test
    void arquivar_quandoDocumentoNaoExisteMais_naoDeveExcluirOrigem() {
        when(documentoRepository.findById(5L)).thenReturn(Optional.empty());

        assertThatCode(() -> listener.arquivar(EVENTO)).doesNotThrowAnyException();

        verify(s3Service, never()).excluir(any());
    }

    @Test
    void arquivar_quandoExclusaoDaOrigemFalha_deveManterNovoPathGravado() {
        doThrow(new IllegalStateException("S3 indisponível")).when(s3Service).excluir(KEY_ORIGEM);

        assertThatCode(() -> listener.arquivar(EVENTO)).doesNotThrowAnyException();

        assertThat(documento.getPath()).isEqualTo(KEY_DESTINO);
        verify(transactionManager).commit(any());
    }
}
