package br.edu.tcc.atividades.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.math.BigDecimal;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.CursoRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
class ExtratoIntegrationTest {

    private static final String NOME_ARQUIVO = "attachment; filename=\"extrato-RF13E001-\\d{8}\\.pdf\"";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private CursoRepository cursoRepository;

    @Autowired
    private CategoriaAtividadeRepository categoriaAtividadeRepository;

    @Autowired
    private ProtocoloRepository protocoloRepository;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    private Usuario aluno;
    private Usuario coordenador;
    private String tokenAluno;
    private String tokenCoordenador;

    @BeforeEach
    void setUp() {
        Curso curso = cursoRepository.save(Curso.builder()
            .nome("Análise e Desenvolvimento de Sistemas")
            .cargaHorariaComplementarExigida(100)
            .build());

        CategoriaAtividade categoria = categoriaAtividadeRepository.save(CategoriaAtividade.builder()
            .nome("RF13 Projeto de extensão")
            .tetoHoras(80)
            .eixoAcademico(EixoAcademico.EXTENSAO)
            .modoCalculo(ModoCalculoCategoria.PERCENTUAL)
            .percentualAproveitamento(new BigDecimal("100.00"))
            .ativa(true)
            .build());

        aluno = salvarAluno("Théo Extrato", "RF13E001", curso);
        Usuario outroAluno = salvarAluno("Outra Aluna Extrato", "RF13E002", curso);

        coordenador = usuarioRepository.save(Usuario.builder()
            .nome("Coordenadora Extrato")
            .email("rf13e.coordenadora@teste.com")
            .senhaHash("hash")
            .role(Role.ROLE_COORDENADOR)
            .build());

        salvarProtocolo(aluno, categoria, StatusProtocolo.APROVADO, new BigDecimal("40.00"), null);
        salvarProtocolo(aluno, categoria, StatusProtocolo.REJEITADO, null, "Certificado ilegível");
        salvarProtocolo(outroAluno, categoria, StatusProtocolo.APROVADO, new BigDecimal("20.00"), null);

        tokenAluno = jwtTokenProvider.gerarToken(aluno.getEmail(), aluno.getRole());
        tokenCoordenador = jwtTokenProvider.gerarToken(coordenador.getEmail(), coordenador.getRole());
    }

    @Test
    void extratoDaCoordenacao_deveRetornarPdfDoAluno() throws Exception {
        byte[] pdf = mockMvc.perform(get("/api/coordenacao/alunos/{id}/extrato", aluno.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_PDF))
            .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, matchesPattern(NOME_ARQUIVO)))
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
            .andReturn().getResponse().getContentAsByteArray();

        assertThat(textoDoPdf(pdf)).contains(
            "Théo Extrato", "RF13E001", "Análise e Desenvolvimento de Sistemas",
            "40 h", "60 h", "Extensão", "RF13 Projeto de extensão",
            "Aprovado", "Rejeitado", "Coordenadora Extrato", "Certificado ilegível");
    }

    @Test
    void extratoDaCoordenacao_deveRetornar404ParaIdInexistente() throws Exception {
        mockMvc.perform(get("/api/coordenacao/alunos/{id}/extrato", Long.MAX_VALUE)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador))
            .andExpect(status().isNotFound())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void extratoDaCoordenacao_deveRetornar404ParaIdDeCoordenador() throws Exception {
        mockMvc.perform(get("/api/coordenacao/alunos/{id}/extrato", coordenador.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador))
            .andExpect(status().isNotFound());
    }

    @Test
    void extratoDaCoordenacao_comTokenDeAluno_deveRetornar403() throws Exception {
        mockMvc.perform(get("/api/coordenacao/alunos/{id}/extrato", aluno.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAluno))
            .andExpect(status().isForbidden());
    }

    @Test
    void extratoDaCoordenacao_semToken_deveRetornar401() throws Exception {
        mockMvc.perform(get("/api/coordenacao/alunos/{id}/extrato", aluno.getId()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void extratoDoAluno_deveRetornarSomenteOProprioExtrato() throws Exception {
        byte[] pdf = mockMvc.perform(get("/api/aluno/extrato")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAluno))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_PDF))
            .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, matchesPattern(NOME_ARQUIVO)))
            .andReturn().getResponse().getContentAsByteArray();

        assertThat(textoDoPdf(pdf)).contains("Théo Extrato", "RF13E001").doesNotContain("Outra Aluna Extrato", "RF13E002");
    }

    @Test
    void extratoDoAluno_comTokenDeCoordenador_deveRetornar403() throws Exception {
        mockMvc.perform(get("/api/aluno/extrato")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador))
            .andExpect(status().isForbidden());
    }

    @Test
    void extratoDoAluno_semToken_deveRetornar401() throws Exception {
        mockMvc.perform(get("/api/aluno/extrato"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void extrato_deveExporContentDispositionParaOFrontEnd() throws Exception {
        mockMvc.perform(get("/api/aluno/extrato")
                .header(HttpHeaders.ORIGIN, "http://localhost:4200")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAluno))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
                containsString(HttpHeaders.CONTENT_DISPOSITION)));
    }

    private Usuario salvarAluno(String nome, String matricula, Curso curso) {
        return usuarioRepository.save(Usuario.builder()
            .nome(nome)
            .email(matricula.toLowerCase() + "@teste.com")
            .senhaHash("hash")
            .role(Role.ROLE_ALUNO)
            .matricula(matricula)
            .curso(curso)
            .build());
    }

    private void salvarProtocolo(Usuario dono, CategoriaAtividade categoria, StatusProtocolo status,
                                 BigDecimal horas, String justificativa) {
        protocoloRepository.save(Protocolo.builder()
            .aluno(dono)
            .categoria(categoria)
            .status(status)
            .cargaHorariaAproveitada(horas)
            .avaliadoPor(coordenador)
            .justificativaDecisao(justificativa)
            .build());
    }

    private String textoDoPdf(byte[] pdf) throws IOException {
        try (PDDocument documento = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(documento).replaceAll("\\s+", " ");
        }
    }
}
