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
import java.nio.charset.StandardCharsets;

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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.LogUsuario;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoUsuario;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.CursoRepository;
import br.edu.tcc.atividades.repository.LogUsuarioRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
class ExtratoIntegrationTest {

    private static final String NOME_ARQUIVO = "attachment; filename=\"extrato-RF13E001-\\d{8}\\.pdf\"";
    private static final String NOME_ARQUIVO_CSV = "attachment; filename=\"extrato-RF13E001-\\d{8}\\.csv\"";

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

    @Autowired
    private LogUsuarioRepository logUsuarioRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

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
    void extratoDaCoordenacao_deveMostrarSemLimiteParaCategoriaSemTeto() throws Exception {
        Curso curso = cursoRepository.save(Curso.builder()
            .nome("Curso Sem Limite")
            .cargaHorariaComplementarExigida(100)
            .build());
        CategoriaAtividade semLimite = categoriaAtividadeRepository.save(CategoriaAtividade.builder()
            .nome("RF13 Seminário sem limite")
            .eixoAcademico(EixoAcademico.ENSINO)
            .modoCalculo(ModoCalculoCategoria.HORAS_FIXAS)
            .horasFixasPorComprovante(new BigDecimal("2"))
            .ativa(true)
            .build());
        Usuario alunoSeminario = salvarAluno("Aluno Seminário", "RF13E003", curso);
        salvarProtocolo(alunoSeminario, semLimite, StatusProtocolo.APROVADO, new BigDecimal("2.00"), null);

        byte[] pdf = mockMvc.perform(get("/api/coordenacao/alunos/{id}/extrato", alunoSeminario.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();

        assertThat(textoDoPdf(pdf)).contains("RF13 Seminário sem limite Ensino 2 h Sem limite").doesNotContain("null");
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
    void extratoCsvDaCoordenacao_deveRetornarUmaLinhaPorCertificadoDoAluno() throws Exception {
        byte[] csv = mockMvc.perform(get("/api/coordenacao/alunos/{id}/extrato/csv", aluno.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador))
            .andExpect(status().isOk())
            .andExpect(content().contentType("text/csv;charset=UTF-8"))
            .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, matchesPattern(NOME_ARQUIVO_CSV)))
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
            .andReturn().getResponse().getContentAsByteArray();

        assertThat(csv).startsWith(0xEF, 0xBB, 0xBF);
        String[] linhas = linhasDoCsv(csv);
        assertThat(linhas).hasSize(3);
        assertThat(linhas[0]).isEqualTo("Matrícula;Nome;Curso;Data de envio;Categoria;Eixo;Status;"
            + "Horas aproveitadas;Avaliador;Justificativa");
        assertThat(linhas[1]).matches("RF13E001;Théo Extrato;Análise e Desenvolvimento de Sistemas;"
            + "\\d{2}/\\d{2}/\\d{4} \\d{2}:\\d{2};RF13 Projeto de extensão;Extensão;Aprovado;40;Coordenadora Extrato;");
        assertThat(linhas[2]).matches("RF13E001;Théo Extrato;Análise e Desenvolvimento de Sistemas;"
            + "\\d{2}/\\d{2}/\\d{4} \\d{2}:\\d{2};RF13 Projeto de extensão;Extensão;Rejeitado;;Coordenadora Extrato;"
            + "Certificado ilegível");
    }

    @Test
    void extratoCsvDaCoordenacao_deveRetornar404ParaIdInexistente() throws Exception {
        mockMvc.perform(get("/api/coordenacao/alunos/{id}/extrato/csv", Long.MAX_VALUE)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador))
            .andExpect(status().isNotFound())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void extratoCsvDaCoordenacao_deveRetornar404ParaIdDeCoordenador() throws Exception {
        mockMvc.perform(get("/api/coordenacao/alunos/{id}/extrato/csv", coordenador.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador))
            .andExpect(status().isNotFound());
    }

    @Test
    void extratoCsvDaCoordenacao_comTokenDeAluno_deveRetornar403() throws Exception {
        mockMvc.perform(get("/api/coordenacao/alunos/{id}/extrato/csv", aluno.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAluno))
            .andExpect(status().isForbidden());
    }

    @Test
    void extratoCsvDaCoordenacao_semToken_deveRetornar401() throws Exception {
        mockMvc.perform(get("/api/coordenacao/alunos/{id}/extrato/csv", aluno.getId()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void extratoCsvDoAluno_deveRetornarSomenteOProprioExtrato() throws Exception {
        byte[] csv = mockMvc.perform(get("/api/aluno/extrato/csv")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAluno))
            .andExpect(status().isOk())
            .andExpect(content().contentType("text/csv;charset=UTF-8"))
            .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, matchesPattern(NOME_ARQUIVO_CSV)))
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
            .andReturn().getResponse().getContentAsByteArray();

        String texto = new String(csv, StandardCharsets.UTF_8);
        assertThat(linhasDoCsv(csv)).hasSize(3);
        assertThat(texto).contains("RF13E001;Théo Extrato").doesNotContain("Outra Aluna Extrato", "RF13E002");
    }

    @Test
    void extratoCsvDoAluno_semCertificados_deveConterSomenteOCabecalho() throws Exception {
        Usuario semCertificados = salvarAluno("Aluno Sem Envio", "RF13E003", null);
        String token = jwtTokenProvider.gerarToken(semCertificados.getEmail(), semCertificados.getRole());

        byte[] csv = mockMvc.perform(get("/api/aluno/extrato/csv")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();

        assertThat(linhasDoCsv(csv)).containsExactly("Matrícula;Nome;Curso;Data de envio;Categoria;Eixo;Status;"
            + "Horas aproveitadas;Avaliador;Justificativa");
    }

    @Test
    void extratoCsvDoAluno_comTokenDeCoordenador_deveRetornar403() throws Exception {
        mockMvc.perform(get("/api/aluno/extrato/csv")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador))
            .andExpect(status().isForbidden());
    }

    @Test
    void extratoCsvDoAluno_semToken_deveRetornar401() throws Exception {
        mockMvc.perform(get("/api/aluno/extrato/csv"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void extratoDaCoordenacao_deveRegistrarLogDoDownloadEmPdf() throws Exception {
        mockMvc.perform(get("/api/coordenacao/alunos/{id}/extrato", aluno.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador)
                .header("X-Forwarded-For", "203.0.113.7, 10.0.0.1"))
            .andExpect(status().isOk());

        assertThat(logUsuarioRepository.findByUsuarioAlvoIdOrderByTimestampDesc(aluno.getId()))
            .singleElement()
            .satisfies(log -> assertarLog(log, AcaoUsuario.EXTRATO_PDF_BAIXADO, "203.0.113.7"));
    }

    @Test
    void extratoCsvDaCoordenacao_deveRegistrarLogDoDownloadEmCsv() throws Exception {
        mockMvc.perform(get("/api/coordenacao/alunos/{id}/extrato/csv", aluno.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador)
                .with(request -> {
                    request.setRemoteAddr("198.51.100.9");
                    return request;
                }))
            .andExpect(status().isOk());

        assertThat(logUsuarioRepository.findByUsuarioAlvoIdOrderByTimestampDesc(aluno.getId()))
            .singleElement()
            .satisfies(log -> assertarLog(log, AcaoUsuario.EXTRATO_CSV_BAIXADO, "198.51.100.9"));
    }

    @Test
    void extratoDaCoordenacao_comIdDeCoordenador_naoDeveRegistrarLog() throws Exception {
        mockMvc.perform(get("/api/coordenacao/alunos/{id}/extrato/csv", coordenador.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador))
            .andExpect(status().isNotFound());

        assertThat(contarLogs()).isZero();
    }

    @Test
    void extratoDoAluno_naoDeveRegistrarLog() throws Exception {
        mockMvc.perform(get("/api/aluno/extrato")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAluno))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/aluno/extrato/csv")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAluno))
            .andExpect(status().isOk());

        assertThat(contarLogs()).isZero();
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

    private void assertarLog(LogUsuario log, AcaoUsuario acao, String ip) {
        assertThat(log.getAutor().getId()).isEqualTo(coordenador.getId());
        assertThat(log.getUsuarioAlvo().getId()).isEqualTo(aluno.getId());
        assertThat(log.getAcao()).isEqualTo(acao);
        assertThat(log.getIpOrigem()).isEqualTo(ip);
        assertThat(log.getTimestamp()).isNotNull();
    }

    private Integer contarLogs() {
        return jdbcTemplate.queryForObject(
            "select count(*) from log_usuario where autor_id in (?, ?) or usuario_alvo_id in (?, ?)", Integer.class,
            aluno.getId(), coordenador.getId(), aluno.getId(), coordenador.getId());
    }

    private String[] linhasDoCsv(byte[] csv) {
        return new String(csv, StandardCharsets.UTF_8).substring(1).split("\r\n");
    }

    private String textoDoPdf(byte[] pdf) throws IOException {
        try (PDDocument documento = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(documento).replaceAll("\\s+", " ");
        }
    }
}
