package br.edu.tcc.atividades.service.extrato;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.stereotype.Component;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfTemplate;
import com.lowagie.text.pdf.PdfWriter;

import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.SituacaoAluno;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;

@Component
public class ExtratoPdfGenerator {

    private static final String FONTE_REGULAR = "/liberation/LiberationSans-Regular.ttf";
    private static final String FONTE_NEGRITO = "/liberation/LiberationSans-Bold.ttf";
    private static final String VAZIO = "—";
    private static final DateTimeFormatter FORMATO_DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FORMATO_DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm");
    private static final Color COR_TEXTO = new Color(30, 41, 59);
    private static final Color COR_SECUNDARIA = new Color(100, 116, 139);
    private static final Color COR_CABECALHO_TABELA = new Color(241, 245, 249);
    private static final Color COR_BORDA = new Color(203, 213, 225);
    private static final float TAMANHO_RODAPE = 7.5f;

    private final BaseFont baseRegular;
    private final BaseFont baseNegrito;
    private final Font fonteTitulo;
    private final Font fonteSecao;
    private final Font fonteTexto;
    private final Font fonteTextoSecundario;
    private final Font fonteTabela;
    private final Font fonteCabecalhoTabela;

    public ExtratoPdfGenerator() {
        this.baseRegular = carregarFonte(FONTE_REGULAR);
        this.baseNegrito = carregarFonte(FONTE_NEGRITO);
        this.fonteTitulo = new Font(baseNegrito, 15, Font.NORMAL, COR_TEXTO);
        this.fonteSecao = new Font(baseNegrito, 11, Font.NORMAL, COR_TEXTO);
        this.fonteTexto = new Font(baseRegular, 9.5f, Font.NORMAL, COR_TEXTO);
        this.fonteTextoSecundario = new Font(baseRegular, 9, Font.NORMAL, COR_SECUNDARIA);
        this.fonteTabela = new Font(baseRegular, 8.5f, Font.NORMAL, COR_TEXTO);
        this.fonteCabecalhoTabela = new Font(baseNegrito, 8.5f, Font.NORMAL, COR_TEXTO);
    }

    public byte[] gerar(ExtratoAluno extrato) {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        Document documento = new Document(PageSize.A4, 40, 40, 40, 50);
        try {
            PdfWriter writer = PdfWriter.getInstance(documento, saida);
            writer.setPageEvent(new Rodape(extrato.emitidoEm()));
            documento.addTitle("Extrato de Atividades Complementares - " + extrato.nome());
            documento.addCreator("Sistema de Atividades Complementares");
            documento.open();

            adicionarCabecalho(documento, extrato);
            adicionarDadosAluno(documento, extrato);
            adicionarResumo(documento, extrato);
            adicionarHorasPorEixo(documento, extrato.horasPorEixo());
            adicionarHorasPorCategoria(documento, extrato.horasPorCategoria());
            adicionarCertificados(documento, extrato.certificados());

            documento.close();
        } catch (DocumentException ex) {
            throw new IllegalStateException("Falha ao gerar o extrato em PDF.", ex);
        }
        return saida.toByteArray();
    }

    private void adicionarCabecalho(Document documento, ExtratoAluno extrato) {
        documento.add(new Paragraph("Extrato de Atividades Complementares", fonteTitulo));
        Paragraph emissao = new Paragraph("Emitido em " + extrato.emitidoEm().format(FORMATO_DATA_HORA), fonteTextoSecundario);
        emissao.setSpacingAfter(6);
        documento.add(emissao);
    }

    private void adicionarDadosAluno(Document documento, ExtratoAluno extrato) {
        documento.add(secao("Dados do aluno"));
        PdfPTable tabela = tabela(new float[] {1, 3});
        linhaRotulo(tabela, "Nome", extrato.nome());
        linhaRotulo(tabela, "Matrícula", textoOuVazio(extrato.matricula()));
        linhaRotulo(tabela, "Curso", extrato.cursoNome() != null ? extrato.cursoNome() : "Curso não vinculado");
        documento.add(tabela);
    }

    private void adicionarResumo(Document documento, ExtratoAluno extrato) {
        documento.add(secao("Resumo"));
        PdfPTable tabela = tabela(new float[] {1, 1, 1, 1, 1});
        cabecalho(tabela, "Carga exigida", "Horas aprovadas", "Saldo", "Concluído", "Situação");
        celula(tabela, extrato.cargaHorariaExigida() != null ? extrato.cargaHorariaExigida() + " h" : VAZIO);
        celula(tabela, horas(extrato.horasAprovadas()));
        celula(tabela, horas(extrato.saldo()));
        celula(tabela, extrato.percentualConcluido() != null ? extrato.percentualConcluido().toPlainString() + "%" : VAZIO);
        celula(tabela, rotulo(extrato.situacao()));
        documento.add(tabela);
    }

    private void adicionarHorasPorEixo(Document documento, List<ExtratoAluno.HorasEixo> horasPorEixo) {
        documento.add(secao("Horas aprovadas por eixo"));
        PdfPTable tabela = tabela(new float[] {3, 1});
        cabecalho(tabela, "Eixo", "Horas");
        horasPorEixo.forEach(linha -> {
            celula(tabela, rotulo(linha.eixo()));
            celula(tabela, horas(linha.horas()));
        });
        documento.add(tabela);
    }

    private void adicionarHorasPorCategoria(Document documento, List<ExtratoAluno.HorasCategoria> horasPorCategoria) {
        documento.add(secao("Horas aprovadas por categoria"));
        if (horasPorCategoria.isEmpty()) {
            documento.add(new Paragraph("Nenhuma hora aprovada até o momento.", fonteTextoSecundario));
            return;
        }
        PdfPTable tabela = tabela(new float[] {5, 1.6f, 1.2f, 1.2f});
        cabecalho(tabela, "Categoria", "Eixo", "Horas", "Teto");
        horasPorCategoria.forEach(linha -> {
            celula(tabela, linha.categoriaNome());
            celula(tabela, rotulo(linha.eixo()));
            celula(tabela, horas(linha.horas()));
            celula(tabela, linha.tetoHoras() + " h");
        });
        documento.add(tabela);
    }

    private void adicionarCertificados(Document documento, List<ExtratoAluno.Certificado> certificados) {
        documento.add(secao("Certificados enviados"));
        if (certificados.isEmpty()) {
            documento.add(new Paragraph("Nenhum certificado enviado.", fonteTextoSecundario));
            return;
        }
        PdfPTable tabela = tabela(new float[] {1.3f, 2.8f, 2, 0.9f, 2.1f, 3});
        cabecalho(tabela, "Envio", "Categoria", "Status", "Horas", "Avaliador", "Justificativa");
        certificados.forEach(certificado -> {
            celula(tabela, certificado.dataEnvio().format(FORMATO_DATA));
            celula(tabela, certificado.categoriaNome());
            celula(tabela, rotulo(certificado.status()));
            celula(tabela, horas(certificado.horasAproveitadas()));
            celula(tabela, textoOuVazio(certificado.avaliadorNome()));
            celula(tabela, textoOuVazio(certificado.justificativa()));
        });
        documento.add(tabela);
    }

    private Paragraph secao(String titulo) {
        Paragraph paragrafo = new Paragraph(titulo, fonteSecao);
        paragrafo.setSpacingBefore(12);
        paragrafo.setSpacingAfter(5);
        return paragrafo;
    }

    private PdfPTable tabela(float[] larguras) {
        PdfPTable tabela = new PdfPTable(larguras);
        tabela.setWidthPercentage(100);
        return tabela;
    }

    private void cabecalho(PdfPTable tabela, String... titulos) {
        for (String titulo : titulos) {
            PdfPCell celula = celulaBase(new Phrase(titulo, fonteCabecalhoTabela));
            celula.setBackgroundColor(COR_CABECALHO_TABELA);
            tabela.addCell(celula);
        }
        tabela.setHeaderRows(1);
    }

    private void linhaRotulo(PdfPTable tabela, String rotulo, String valor) {
        PdfPCell celulaRotulo = celulaBase(new Phrase(rotulo, fonteCabecalhoTabela));
        celulaRotulo.setBackgroundColor(COR_CABECALHO_TABELA);
        tabela.addCell(celulaRotulo);
        tabela.addCell(celulaBase(new Phrase(valor, fonteTexto)));
    }

    private void celula(PdfPTable tabela, String texto) {
        tabela.addCell(celulaBase(new Phrase(texto, fonteTabela)));
    }

    private PdfPCell celulaBase(Phrase conteudo) {
        PdfPCell celula = new PdfPCell(conteudo);
        celula.setPadding(4);
        celula.setBorderColor(COR_BORDA);
        celula.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return celula;
    }

    private static String horas(BigDecimal valor) {
        return valor != null ? valor.setScale(0, RoundingMode.FLOOR).toPlainString() + " h" : VAZIO;
    }

    private static String textoOuVazio(String texto) {
        return texto != null && !texto.isBlank() ? texto : VAZIO;
    }

    private static String rotulo(StatusProtocolo status) {
        return switch (status) {
            case ENVIADO -> "Enviado";
            case PROCESSANDO_OCR -> "Em processamento";
            case AGUARDANDO_AUDITORIA -> "Aguardando auditoria";
            case REVISAO_NECESSARIA -> "Revisão necessária";
            case APROVADO -> "Aprovado";
            case REJEITADO -> "Rejeitado";
        };
    }

    private static String rotulo(EixoAcademico eixo) {
        return switch (eixo) {
            case ENSINO -> "Ensino";
            case PESQUISA -> "Pesquisa";
            case EXTENSAO -> "Extensão";
        };
    }

    private static String rotulo(SituacaoAluno situacao) {
        return switch (situacao) {
            case APTO -> "Apto";
            case PENDENTE -> "Pendente";
        };
    }

    private static BaseFont carregarFonte(String recurso) {
        try (InputStream entrada = ExtratoPdfGenerator.class.getResourceAsStream(recurso)) {
            if (entrada == null) {
                throw new IllegalStateException("Fonte não encontrada no classpath: " + recurso);
            }
            return BaseFont.createFont(recurso, BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, entrada.readAllBytes(), null);
        } catch (IOException ex) {
            throw new UncheckedIOException("Falha ao carregar a fonte " + recurso, ex);
        }
    }

    private class Rodape extends PdfPageEventHelper {

        private final String textoGeracao;
        private PdfTemplate totalPaginas;

        Rodape(LocalDateTime emitidoEm) {
            this.textoGeracao = "Gerado pelo Sistema de Atividades Complementares em " + emitidoEm.format(FORMATO_DATA_HORA);
        }

        @Override
        public void onOpenDocument(PdfWriter writer, Document documento) {
            totalPaginas = writer.getDirectContent().createTemplate(20, TAMANHO_RODAPE + 2);
        }

        @Override
        public void onEndPage(PdfWriter writer, Document documento) {
            PdfContentByte conteudo = writer.getDirectContent();
            Font fonteRodape = new Font(baseRegular, TAMANHO_RODAPE, Font.NORMAL, COR_SECUNDARIA);
            float y = documento.bottom() - 20;

            ColumnText.showTextAligned(conteudo, Element.ALIGN_LEFT,
                new Phrase(textoGeracao, fonteRodape), documento.left(), y, 0);

            String pagina = "Página " + writer.getPageNumber() + " de ";
            float larguraTotal = 20;
            float xFimTexto = documento.right() - larguraTotal;
            ColumnText.showTextAligned(conteudo, Element.ALIGN_RIGHT,
                new Phrase(pagina, fonteRodape), xFimTexto, y, 0);
            conteudo.addTemplate(totalPaginas, xFimTexto + 2, y);
        }

        @Override
        public void onCloseDocument(PdfWriter writer, Document documento) {
            totalPaginas.beginText();
            totalPaginas.setFontAndSize(baseRegular, TAMANHO_RODAPE);
            totalPaginas.setColorFill(COR_SECUNDARIA);
            totalPaginas.setTextMatrix(0, 0);
            totalPaginas.showText(String.valueOf(writer.getPageNumber() - 1));
            totalPaginas.endText();
        }
    }
}
