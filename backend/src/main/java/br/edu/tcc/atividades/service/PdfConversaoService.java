package br.edu.tcc.atividades.service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.stereotype.Service;

/**
 * O Amazon Textract, nas operações síncronas (AnalyzeDocument via bytes inline), só aceita
 * PDF de página única — um PDF de 2+ páginas é rejeitado com UnsupportedDocumentException.
 * Para não depender do número de páginas do certificado enviado, renderizamos sempre a
 * primeira página como imagem antes de montar o payload do Textract.
 */
@Service
public class PdfConversaoService {

    private static final float DPI = 200f;

    public byte[] converterPrimeiraPaginaParaPng(byte[] pdfBytes) {
        try (PDDocument documento = Loader.loadPDF(pdfBytes)) {
            if (documento.getNumberOfPages() == 0) {
                throw new IllegalArgumentException("PDF não possui páginas.");
            }

            PDFRenderer renderer = new PDFRenderer(documento);
            BufferedImage imagem = renderer.renderImageWithDPI(0, DPI);

            ByteArrayOutputStream saida = new ByteArrayOutputStream();
            ImageIO.write(imagem, "png", saida);
            return saida.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Falha ao converter PDF para imagem", e);
        }
    }
}
