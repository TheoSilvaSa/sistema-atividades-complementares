package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

class ImagemPreProcessamentoServiceTest {

    private final ImagemPreProcessamentoService service = new ImagemPreProcessamentoService();

    @Test
    void preProcessar_deveConverterImagemParaEscalaDeCinza() throws IOException {
        byte[] imagemColorida = criarImagemPngColoridaDeTeste();

        byte[] resultado = service.preProcessar(imagemColorida, "image/png");

        BufferedImage processada = ImageIO.read(new ByteArrayInputStream(resultado));
        assertThat(processada).isNotNull();

        int rgb = processada.getRGB(5, 5);
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        assertThat(r).isEqualTo(g);
        assertThat(g).isEqualTo(b);
    }

    @Test
    void preProcessar_deveFuncionarParaContentTypeJpeg() throws IOException {
        byte[] imagemColorida = criarImagemJpegColoridaDeTeste();

        byte[] resultado = service.preProcessar(imagemColorida, "image/jpeg");

        assertThat(ImageIO.read(new ByteArrayInputStream(resultado))).isNotNull();
    }

    @Test
    void preProcessar_deveRetornarConteudoOriginalParaTiposNaoSuportados() {
        byte[] pdfFake = "conteudo-pdf-simulado".getBytes(StandardCharsets.UTF_8);

        byte[] resultado = service.preProcessar(pdfFake, "application/pdf");

        assertThat(resultado).isEqualTo(pdfFake);
    }

    @Test
    void preProcessar_deveLancarExcecaoParaImagemInvalida() {
        byte[] bytesInvalidos = "nao-e-uma-imagem".getBytes(StandardCharsets.UTF_8);

        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
            () -> service.preProcessar(bytesInvalidos, "image/png"));
    }

    private byte[] criarImagemPngColoridaDeTeste() throws IOException {
        BufferedImage imagem = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = imagem.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, 10, 10);
        g.dispose();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(imagem, "png", out);
        return out.toByteArray();
    }

    private byte[] criarImagemJpegColoridaDeTeste() throws IOException {
        BufferedImage imagem = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = imagem.createGraphics();
        g.setColor(Color.BLUE);
        g.fillRect(0, 0, 10, 10);
        g.dispose();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(imagem, "jpg", out);
        return out.toByteArray();
    }
}
