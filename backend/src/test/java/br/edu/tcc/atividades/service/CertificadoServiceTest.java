package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.edu.tcc.atividades.domain.entity.Documento;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.dto.response.DocumentoResponse;
import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.DocumentoRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;

class CertificadoServiceTest {

    private UsuarioRepository usuarioRepository;
    private ProtocoloRepository protocoloRepository;
    private DocumentoRepository documentoRepository;
    private S3Service s3Service;
    private CertificadoService certificadoService;

    @BeforeEach
    void setUp() {
        usuarioRepository = mock(UsuarioRepository.class);
        CategoriaAtividadeRepository categoriaAtividadeRepository = mock(CategoriaAtividadeRepository.class);
        protocoloRepository = mock(ProtocoloRepository.class);
        documentoRepository = mock(DocumentoRepository.class);
        s3Service = mock(S3Service.class);
        ImagemPreProcessamentoService imagemPreProcessamentoService = mock(ImagemPreProcessamentoService.class);
        TextractService textractService = mock(TextractService.class);

        certificadoService = new CertificadoService(
            usuarioRepository, categoriaAtividadeRepository, protocoloRepository,
            documentoRepository, s3Service, imagemPreProcessamentoService, textractService);
    }

    @Test
    void obterDocumento_deveRetornarUrlAssinadaQuandoProtocoloPertenceAoAluno() {
        Usuario aluno = Usuario.builder().id(1L).nome("Aluno Teste").email("aluno@teste.com").role(Role.ROLE_ALUNO).build();
        Protocolo protocolo = Protocolo.builder().id(10L).aluno(aluno).build();
        Documento documento = Documento.builder().protocolo(protocolo).path("processados/2026/1/10_hash.pdf").build();

        when(usuarioRepository.findByEmail("aluno@teste.com")).thenReturn(Optional.of(aluno));
        when(protocoloRepository.findById(10L)).thenReturn(Optional.of(protocolo));
        when(documentoRepository.findByProtocoloId(10L)).thenReturn(Optional.of(documento));
        when(s3Service.gerarPresignedUrl("processados/2026/1/10_hash.pdf")).thenReturn("https://bucket-teste.s3.amazonaws.com/url-assinada");

        DocumentoResponse resultado = certificadoService.obterDocumento(10L, "aluno@teste.com");

        assertThat(resultado.presignedUrl()).isEqualTo("https://bucket-teste.s3.amazonaws.com/url-assinada");
    }

    @Test
    void obterDocumento_deveLancarNaoEncontradoQuandoProtocoloPertenceAOutroAluno() {
        Usuario alunoAutenticado = Usuario.builder().id(1L).nome("Aluno A").email("alunoA@teste.com").role(Role.ROLE_ALUNO).build();
        Usuario outroAluno = Usuario.builder().id(2L).nome("Aluno B").email("alunoB@teste.com").role(Role.ROLE_ALUNO).build();
        Protocolo protocoloDeOutroAluno = Protocolo.builder().id(20L).aluno(outroAluno).build();

        when(usuarioRepository.findByEmail("alunoA@teste.com")).thenReturn(Optional.of(alunoAutenticado));
        when(protocoloRepository.findById(20L)).thenReturn(Optional.of(protocoloDeOutroAluno));

        assertThatThrownBy(() -> certificadoService.obterDocumento(20L, "alunoA@teste.com"))
            .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void obterDocumento_deveLancarNaoEncontradoQuandoProtocoloNaoExiste() {
        Usuario aluno = Usuario.builder().id(1L).nome("Aluno Teste").email("aluno@teste.com").role(Role.ROLE_ALUNO).build();
        when(usuarioRepository.findByEmail("aluno@teste.com")).thenReturn(Optional.of(aluno));
        when(protocoloRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> certificadoService.obterDocumento(999L, "aluno@teste.com"))
            .isInstanceOf(RecursoNaoEncontradoException.class);
    }
}
