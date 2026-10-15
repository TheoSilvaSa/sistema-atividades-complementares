package br.edu.tcc.atividades.service.extrato;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.SituacaoAluno;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;

class ExtratoPdfGeneratorTest {

    private static final LocalDateTime EMISSAO = LocalDateTime.of(2026, 10, 6, 12, 30);

    private final ExtratoPdfGenerator gerador = new ExtratoPdfGenerator();

    @Test
    void gerar_deveProduzirPdfComTodasAsSecoesEAcentuacaoCorreta() throws IOException {
        byte[] pdf = gerador.gerar(extrato("Théo da Conceição", "Análise e Desenvolvimento de Sistemas", List.of(
            new ExtratoAluno.Certificado(LocalDateTime.of(2026, 3, 10, 9, 0), "Projeto de extensão",
                EixoAcademico.EXTENSAO, StatusProtocolo.APROVADO, new BigDecimal("40"), "Coordenadora Maria", null),
            new ExtratoAluno.Certificado(LocalDateTime.of(2026, 4, 1, 10, 0), "Visita técnica",
                EixoAcademico.EXTENSAO, StatusProtocolo.REJEITADO, null, "Coordenadora Maria",
                "Certificado ilegível, reenviar."),
            new ExtratoAluno.Certificado(LocalDateTime.of(2026, 5, 2, 10, 0), "Monitoria",
                EixoAcademico.ENSINO, StatusProtocolo.REVISAO_NECESSARIA, null, null, null))));

        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");

        try (PDDocument documento = Loader.loadPDF(pdf)) {
            String texto = textoNormalizado(documento, 1, 1);

            assertThat(documento.getNumberOfPages()).isEqualTo(1);
            assertThat(texto).contains(
                "Extrato de Atividades Complementares",
                "Emitido em 06/10/2026 às 12:30",
                "Dados do aluno", "Théo da Conceição", "Matrícula", "2024001",
                "Análise e Desenvolvimento de Sistemas",
                "Resumo", "200 h", "125 h", "75 h", "62%", "Pendente",
                "Horas aprovadas por eixo", "Ensino", "Pesquisa", "Extensão",
                "Horas aprovadas por categoria", "Projeto de extensão",
                "Certificados enviados", "10/03/2026", "Aprovado", "Rejeitado", "Em análise",
                "Coordenadora Maria", "Certificado ilegível, reenviar.");
            assertThat(texto).contains("Página 1 de 1");
            assertThat(fontesDaPagina(documento, 0)).isNotEmpty().allSatisfy(fonte -> {
                assertThat(fonte.isEmbedded()).isTrue();
                assertThat(fonte.getName()).contains("LiberationSans");
            });
        }
    }

    @Test
    void gerar_deveMostrarSemLimiteParaCategoriaSemTeto() throws IOException {
        ExtratoAluno extrato = new ExtratoAluno("Aluno", "2024001", "Curso", 200, new BigDecimal("50"),
            new BigDecimal("150"), new BigDecimal("25"), SituacaoAluno.PENDENTE, horasPorEixo(50, 0, 0),
            List.of(
                new ExtratoAluno.HorasCategoria("Seminários na Fatesg", EixoAcademico.ENSINO, new BigDecimal("20"), null),
                new ExtratoAluno.HorasCategoria("Monitoria", EixoAcademico.ENSINO, new BigDecimal("30"), 30)),
            List.of(), EMISSAO);

        try (PDDocument documento = Loader.loadPDF(gerador.gerar(extrato))) {
            String texto = textoNormalizado(documento, 1, 1);

            assertThat(texto).contains("Seminários na Fatesg Ensino 20 h Sem limite", "Monitoria Ensino 30 h 30 h");
            assertThat(texto).doesNotContain("null");
        }
    }

    @Test
    void gerar_deveIndicarAusenciaDeCursoEDeCertificados() throws IOException {
        ExtratoAluno extrato = new ExtratoAluno("Aluna Sem Curso", null, null, null, BigDecimal.ZERO, null, null,
            SituacaoAluno.PENDENTE, horasPorEixo(0, 0, 0), List.of(), List.of(), EMISSAO);

        try (PDDocument documento = Loader.loadPDF(gerador.gerar(extrato))) {
            String texto = textoNormalizado(documento, 1, 1);

            assertThat(texto).contains("Curso não vinculado", "Nenhuma hora aprovada até o momento.",
                "Nenhum certificado enviado.");
        }
    }

    @Test
    void gerar_deveRepetirOCabecalhoDaTabelaENumerarAsPaginas() throws IOException {
        List<ExtratoAluno.Certificado> certificados = new ArrayList<>();
        IntStream.rangeClosed(1, 90).forEach(i -> certificados.add(new ExtratoAluno.Certificado(
            LocalDateTime.of(2026, 1, 1, 8, 0).plusDays(i), "Categoria " + i, EixoAcademico.ENSINO, StatusProtocolo.APROVADO,
            BigDecimal.ONE, "Coordenadora Maria", null)));

        try (PDDocument documento = Loader.loadPDF(gerador.gerar(extrato("Aluno", "Curso", certificados)))) {
            int totalPaginas = documento.getNumberOfPages();
            assertThat(totalPaginas).isGreaterThan(1);

            for (int pagina = 2; pagina <= totalPaginas; pagina++) {
                String texto = textoNormalizado(documento, pagina, pagina);

                assertThat(texto).contains("Envio Categoria Status Horas Avaliador Justificativa");
                assertThat(texto).contains("Página " + pagina + " de " + totalPaginas);
            }
        }
    }

    private ExtratoAluno extrato(String nome, String curso, List<ExtratoAluno.Certificado> certificados) {
        return new ExtratoAluno(nome, "2024001", curso, 200, new BigDecimal("125"), new BigDecimal("75"),
            new BigDecimal("62"), SituacaoAluno.PENDENTE, horasPorEixo(60, 0, 65),
            List.of(
                new ExtratoAluno.HorasCategoria("Monitoria", EixoAcademico.ENSINO, new BigDecimal("60"), 80),
                new ExtratoAluno.HorasCategoria("Projeto de extensão", EixoAcademico.EXTENSAO, new BigDecimal("65"), 80)),
            certificados, EMISSAO);
    }

    private List<ExtratoAluno.HorasEixo> horasPorEixo(int ensino, int pesquisa, int extensao) {
        return List.of(
            new ExtratoAluno.HorasEixo(EixoAcademico.ENSINO, BigDecimal.valueOf(ensino)),
            new ExtratoAluno.HorasEixo(EixoAcademico.PESQUISA, BigDecimal.valueOf(pesquisa)),
            new ExtratoAluno.HorasEixo(EixoAcademico.EXTENSAO, BigDecimal.valueOf(extensao)));
    }

    private String textoNormalizado(PDDocument documento, int paginaInicial, int paginaFinal) throws IOException {
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setStartPage(paginaInicial);
        stripper.setEndPage(paginaFinal);
        return stripper.getText(documento).replaceAll("\\s+", " ");
    }

    private List<PDFont> fontesDaPagina(PDDocument documento, int indice) throws IOException {
        PDResources recursos = documento.getPage(indice).getResources();
        List<PDFont> fontes = new ArrayList<>();
        for (COSName nome : recursos.getFontNames()) {
            fontes.add(recursos.getFont(nome));
        }
        return fontes;
    }
}
