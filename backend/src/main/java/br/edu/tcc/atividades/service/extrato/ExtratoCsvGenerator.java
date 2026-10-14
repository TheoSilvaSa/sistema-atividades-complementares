package br.edu.tcc.atividades.service.extrato;

import static br.edu.tcc.atividades.service.extrato.RotulosExtrato.rotulo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.stereotype.Component;

@Component
public class ExtratoCsvGenerator {

    private static final String BOM = "﻿";
    private static final String SEPARADOR = ";";
    private static final String FIM_DE_LINHA = "\r\n";
    private static final DateTimeFormatter FORMATO_DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final List<String> CABECALHO = List.of("Matrícula", "Nome", "Curso", "Data de envio", "Categoria",
        "Eixo", "Status", "Horas aproveitadas", "Avaliador", "Justificativa");

    public byte[] gerar(ExtratoAluno extrato) {
        StringBuilder csv = new StringBuilder(BOM);
        linha(csv, CABECALHO);
        extrato.certificados().forEach(certificado -> linha(csv, List.of(
            texto(extrato.matricula()),
            texto(extrato.nome()),
            texto(extrato.cursoNome()),
            certificado.dataEnvio().format(FORMATO_DATA_HORA),
            texto(certificado.categoriaNome()),
            rotulo(certificado.eixo()),
            rotulo(certificado.status()),
            horas(certificado.horasAproveitadas()),
            texto(certificado.avaliadorNome()),
            texto(certificado.justificativa()))));
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static void linha(StringBuilder csv, List<String> campos) {
        csv.append(String.join(SEPARADOR, campos.stream().map(ExtratoCsvGenerator::escapar).toList()))
            .append(FIM_DE_LINHA);
    }

    private static String escapar(String campo) {
        if (campo.contains(SEPARADOR) || campo.contains("\"") || campo.contains("\r") || campo.contains("\n")) {
            return "\"" + campo.replace("\"", "\"\"") + "\"";
        }
        return campo;
    }

    private static String texto(String valor) {
        if (valor == null) {
            return "";
        }
        return !valor.isEmpty() && "=+-@\t\r".indexOf(valor.charAt(0)) >= 0 ? "'" + valor : valor;
    }

    private static String horas(BigDecimal valor) {
        return valor != null ? valor.setScale(0, RoundingMode.FLOOR).toPlainString() : "";
    }
}
