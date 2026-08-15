package br.edu.tcc.atividades.service;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.BufferedImageOp;
import java.awt.image.ConvolveOp;
import java.awt.image.Kernel;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;

import javax.imageio.ImageIO;

import org.springframework.stereotype.Service;

@Service
public class ImagemPreProcessamentoService {

    private static final Set<String> TIPOS_SUPORTADOS = Set.of("image/png", "image/jpeg", "image/jpg");

    public byte[] preProcessar(byte[] conteudo, String contentType) {
        if (contentType == null || !TIPOS_SUPORTADOS.contains(contentType.toLowerCase(Locale.ROOT))) {
            return conteudo;
        }

        try {
            BufferedImage original = ImageIO.read(new ByteArrayInputStream(conteudo));
            if (original == null) {
                throw new IllegalArgumentException("Não foi possível decodificar a imagem enviada");
            }

            BufferedImage escalaDeCinza = converterParaEscalaDeCinza(original);
            BufferedImage semRuido = removerRuido(escalaDeCinza);

            ByteArrayOutputStream output = new ByteArrayOutputStream();
            ImageIO.write(semRuido, "png", output);
            return output.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Falha ao pré-processar imagem", e);
        }
    }

    private BufferedImage converterParaEscalaDeCinza(BufferedImage original) {
        BufferedImage cinza = new BufferedImage(original.getWidth(), original.getHeight(), BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g2d = cinza.createGraphics();
        g2d.drawImage(original, 0, 0, null);
        g2d.dispose();
        return cinza;
    }

    private BufferedImage removerRuido(BufferedImage imagem) {
        float valorMedia = 1f / 9f;
        float[] kernelBoxBlur = {
            valorMedia, valorMedia, valorMedia,
            valorMedia, valorMedia, valorMedia,
            valorMedia, valorMedia, valorMedia
        };
        BufferedImageOp filtro = new ConvolveOp(new Kernel(3, 3, kernelBoxBlur), ConvolveOp.EDGE_NO_OP, null);
        return filtro.filter(imagem, null);
    }
}
