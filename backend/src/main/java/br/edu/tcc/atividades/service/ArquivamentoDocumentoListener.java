package br.edu.tcc.atividades.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.repository.DocumentoRepository;
import lombok.extern.slf4j.Slf4j;

/**
 * Move o arquivo para processados/ só depois do commit da decisão, na ordem cópia, novo path e
 * exclusão da origem: em qualquer falha o path gravado aponta para um objeto que existe.
 */
@Slf4j
@Component
public class ArquivamentoDocumentoListener {

    private final S3Service s3Service;
    private final DocumentoRepository documentoRepository;
    private final TransactionTemplate novaTransacao;

    public ArquivamentoDocumentoListener(S3Service s3Service, DocumentoRepository documentoRepository,
                                         PlatformTransactionManager transactionManager) {
        this.s3Service = s3Service;
        this.documentoRepository = documentoRepository;
        this.novaTransacao = new TransactionTemplate(transactionManager);
        this.novaTransacao.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void arquivar(DocumentoDecididoEvent evento) {
        String keyDestino;
        try {
            keyDestino = s3Service.copiarParaProcessados(evento.keyOrigem(), evento.alunoId(), evento.protocoloId(),
                evento.hashSha256(), evento.extensao());
        } catch (RuntimeException ex) {
            registrarFalha(evento, "copia", ex);
            return;
        }

        try {
            novaTransacao.executeWithoutResult(status -> documentoRepository.findById(evento.documentoId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Documento não encontrado: id=" + evento.documentoId()))
                .setPath(keyDestino));
        } catch (RuntimeException ex) {
            registrarFalha(evento, "atualizacao_path", ex);
            return;
        }

        try {
            s3Service.excluir(evento.keyOrigem());
        } catch (RuntimeException ex) {
            registrarFalha(evento, "exclusao_origem", ex);
        }
    }

    private void registrarFalha(DocumentoDecididoEvent evento, String etapa, RuntimeException ex) {
        log.error("Falha ao arquivar documento protocolo={} documento={} etapa={} origem={}",
            evento.protocoloId(), evento.documentoId(), etapa, evento.keyOrigem(), ex);
    }
}
