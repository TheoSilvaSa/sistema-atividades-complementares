package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.enums.AcaoAuditoria;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.dto.request.DecisaoAuditoriaRequest;
import br.edu.tcc.atividades.exception.RegraNegocioException;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.DocumentoRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import jakarta.servlet.http.HttpServletRequest;

class ProtocoloTriagemServiceTest {

    private static final Long PROTOCOLO_ID = 1L;

    private ProtocoloRepository protocoloRepository;
    private AuditoriaService auditoriaService;
    private UsuarioRepository usuarioRepository;
    private ProtocoloTriagemService protocoloTriagemService;

    @BeforeEach
    void setUp() {
        protocoloRepository = mock(ProtocoloRepository.class);
        DocumentoRepository documentoRepository = mock(DocumentoRepository.class);
        usuarioRepository = mock(UsuarioRepository.class);
        CategoriaAtividadeRepository categoriaAtividadeRepository = mock(CategoriaAtividadeRepository.class);
        S3Service s3Service = mock(S3Service.class);
        RegraCalculoService regraCalculoService = mock(RegraCalculoService.class);
        auditoriaService = mock(AuditoriaService.class);

        protocoloTriagemService = new ProtocoloTriagemService(
            protocoloRepository, documentoRepository, usuarioRepository,
            categoriaAtividadeRepository, s3Service, regraCalculoService, auditoriaService);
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
            .isInstanceOf(RegraNegocioException.class)
            .hasMessage("Protocolo já finalizado não permite novas decisões.");

        verifyNoInteractions(usuarioRepository);
        verify(auditoriaService, never()).registrar(any(), any(), any(), any(), any());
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
            .isInstanceOf(RegraNegocioException.class)
            .hasMessage("Protocolo já finalizado não permite novas decisões.");
    }
}
