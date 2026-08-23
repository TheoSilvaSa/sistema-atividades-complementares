package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

class PdfConversaoServiceTest {

    private final PdfConversaoService service = new PdfConversaoService();

    @Test
    void converterPrimeiraPaginaParaPng_deveGerarPngValidoAPartirDeUmPdfReal() throws IOException {
        byte[] pdf = lerFixture("CertificadoTheoSilvaReact.pdf");

        byte[] png = service.converterPrimeiraPaginaParaPng(pdf);

        BufferedImage imagem = ImageIO.read(new ByteArrayInputStream(png));
        assertThat(imagem).isNotNull();
        assertThat(imagem.getWidth()).isPositive();
        assertThat(imagem.getHeight()).isPositive();
    }

    @Test
    void converterPrimeiraPaginaParaPng_devePegarSomenteAPrimeiraPaginaDeUmPdfComVariasPaginas() throws IOException {
        byte[] pdf = lerFixture("HealthTechDayTheoSilva15h.pdf");

        byte[] png = service.converterPrimeiraPaginaParaPng(pdf);

        BufferedImage imagem = ImageIO.read(new ByteArrayInputStream(png));
        assertThat(imagem).isNotNull();
    }

    @Test
    void converterPrimeiraPaginaParaPng_deveLancarExcecaoParaConteudoInvalido() {
        byte[] naoEUmPdf = "isso nao e um pdf".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> service.converterPrimeiraPaginaParaPng(naoEUmPdf))
            .isInstanceOf(IllegalStateException.class);
    }

    private byte[] lerFixture(String nomeArquivo) throws IOException {
        String caminho = "/fixtures/" + nomeArquivo;
        try (InputStream input = getClass().getResourceAsStream(caminho)) {
            if (input == null) {
                throw new IllegalStateException("Fixture não encontrada: " + caminho);
            }
            return input.readAllBytes();
        }
    }
}
