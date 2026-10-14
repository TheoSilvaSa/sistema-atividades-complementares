package br.edu.tcc.atividades.service.extrato;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.SituacaoAluno;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;

class ExtratoCsvGeneratorTest {

    private static final String BOM = "﻿";
    private static final String CABECALHO = "Matrícula;Nome;Curso;Data de envio;Categoria;Eixo;Status;"
        + "Horas aproveitadas;Avaliador;Justificativa\r\n";

    private final ExtratoCsvGenerator gerador = new ExtratoCsvGenerator();

    @Test
    void gerar_deveEscreverUmaLinhaPorCertificadoNaOrdemRecebida() {
        String csv = gerar(extrato("2024001", "Théo da Conceição", "Análise e Desenvolvimento de Sistemas", List.of(
            certificado(LocalDateTime.of(2026, 3, 10, 9, 5), "Projeto de extensão", EixoAcademico.EXTENSAO,
                StatusProtocolo.APROVADO, new BigDecimal("40"), "Coordenadora Maria", null),
            certificado(LocalDateTime.of(2026, 4, 1, 14, 30), "Visita técnica", EixoAcademico.EXTENSAO,
                StatusProtocolo.REJEITADO, null, "Coordenadora Maria", "Certificado ilegível"),
            certificado(LocalDateTime.of(2026, 5, 2, 10, 0), "Monitoria", EixoAcademico.ENSINO,
                StatusProtocolo.REVISAO_NECESSARIA, null, null, null))));

        assertThat(csv).isEqualTo(BOM + CABECALHO
            + "2024001;Théo da Conceição;Análise e Desenvolvimento de Sistemas;10/03/2026 09:05;Projeto de extensão;"
            + "Extensão;Aprovado;40;Coordenadora Maria;\r\n"
            + "2024001;Théo da Conceição;Análise e Desenvolvimento de Sistemas;01/04/2026 14:30;Visita técnica;"
            + "Extensão;Rejeitado;;Coordenadora Maria;Certificado ilegível\r\n"
            + "2024001;Théo da Conceição;Análise e Desenvolvimento de Sistemas;02/05/2026 10:00;Monitoria;"
            + "Ensino;Em análise;;;\r\n");
    }

    @ParameterizedTest
    @EnumSource(value = StatusProtocolo.class, names = {"ENVIADO", "PROCESSANDO_OCR", "AGUARDANDO_AUDITORIA", "REVISAO_NECESSARIA"})
    void gerar_statusNaoDecidido_deveAparecerComoEmAnalise(StatusProtocolo status) {
        String csv = gerar(extrato("2024001", "Aluno", "Curso", List.of(certificado(
            LocalDateTime.of(2026, 3, 10, 9, 0), "Monitoria", EixoAcademico.ENSINO, status, null, null, null))));

        assertThat(linhas(csv)[1]).isEqualTo("2024001;Aluno;Curso;10/03/2026 09:00;Monitoria;Ensino;Em análise;;;");
    }

    @Test
    void gerar_deveCodificarEmUtf8ComBom() {
        byte[] csv = gerador.gerar(extrato("2024001", "Aluno", "Curso", List.of()));

        assertThat(csv).startsWith(0xEF, 0xBB, 0xBF);
    }

    @Test
    void gerar_semCertificados_deveConterSomenteOCabecalho() {
        assertThat(gerar(extrato("2024001", "Aluno", "Curso", List.of()))).isEqualTo(BOM + CABECALHO);
    }

    @Test
    void gerar_semCursoEMatricula_deveDeixarAsCelulasVazias() {
        String csv = gerar(extrato(null, "Aluna Sem Curso", null, List.of(certificadoSimples("Monitoria"))));

        assertThat(linhas(csv)[1]).startsWith(";Aluna Sem Curso;;");
    }

    @Test
    void gerar_deveTruncarHorasSemCasasDecimais() {
        String csv = gerar(extrato("2024001", "Aluno", "Curso", List.of(certificado(
            LocalDateTime.of(2026, 3, 10, 9, 0), "Monitoria", EixoAcademico.ENSINO, StatusProtocolo.APROVADO,
            new BigDecimal("12.90"), "Coordenadora", null))));

        assertThat(linhas(csv)[1]).contains(";Aprovado;12;");
    }

    @Test
    void gerar_deveColocarEntreAspasCamposComSeparadorAspasOuQuebraDeLinha() {
        String csv = gerar(extrato("2024001", "Aluno", "Curso", List.of(certificado(
            LocalDateTime.of(2026, 3, 10, 9, 0), "Palestra; seminário", EixoAcademico.ENSINO,
            StatusProtocolo.REJEITADO, null, "Coordenadora \"Maria\"", "Linha 1\nLinha 2\r\nLinha 3"))));

        assertThat(csv).contains(";\"Palestra; seminário\";", ";\"Coordenadora \"\"Maria\"\"\";",
            ";\"Linha 1\nLinha 2\r\nLinha 3\"\r\n");
    }

    @ParameterizedTest
    @ValueSource(strings = {"=SOMA(A1:A2)", "+55 62", "-1", "@cmd", "\tvalor"})
    void gerar_deveNeutralizarFormulaEmTodosOsCamposDeTexto(String perigoso) {
        String csv = gerar(extrato(perigoso, perigoso, perigoso, List.of(certificado(
            LocalDateTime.of(2026, 3, 10, 9, 0), perigoso, EixoAcademico.ENSINO, StatusProtocolo.REJEITADO,
            null, perigoso, perigoso))));

        String neutralizado = "'" + perigoso;
        assertThat(linhas(csv)[1]).isEqualTo(String.join(";", neutralizado, neutralizado, neutralizado,
            "10/03/2026 09:00", neutralizado, "Ensino", "Rejeitado", "", neutralizado, neutralizado));
    }

    @Test
    void gerar_deveNeutralizarFormulaIniciadaPorRetornoDeCarroEColocarEntreAspas() {
        String csv = gerar(extrato("2024001", "Aluno", "Curso", List.of(certificado(
            LocalDateTime.of(2026, 3, 10, 9, 0), "Monitoria", EixoAcademico.ENSINO, StatusProtocolo.REJEITADO,
            null, "Coordenadora", "\r=1+1"))));

        assertThat(csv).endsWith(";\"'\r=1+1\"\r\n");
    }

    @Test
    void gerar_naoDeveAlterarTextoQueApenasContemCaracteresDeFormula() {
        String csv = gerar(extrato("2024-001", "Ana Maria-Souza", "Curso", List.of(certificado(
            LocalDateTime.of(2026, 3, 10, 9, 0), "E-mail marketing", EixoAcademico.EXTENSAO, StatusProtocolo.REJEITADO,
            null, "Coord. @fatesg", "Valor = 10 + 5"))));

        assertThat(linhas(csv)[1]).isEqualTo("2024-001;Ana Maria-Souza;Curso;10/03/2026 09:00;E-mail marketing;"
            + "Extensão;Rejeitado;;Coord. @fatesg;Valor = 10 + 5");
    }

    private String gerar(ExtratoAluno extrato) {
        return new String(gerador.gerar(extrato), StandardCharsets.UTF_8);
    }

    private static String[] linhas(String csv) {
        return csv.split("\r\n");
    }

    private static ExtratoAluno extrato(String matricula, String nome, String curso,
                                        List<ExtratoAluno.Certificado> certificados) {
        return new ExtratoAluno(nome, matricula, curso, 200, BigDecimal.ZERO, null, null, SituacaoAluno.PENDENTE,
            List.of(), List.of(), certificados, LocalDateTime.of(2026, 10, 14, 12, 0));
    }

    private static ExtratoAluno.Certificado certificadoSimples(String categoria) {
        return certificado(LocalDateTime.of(2026, 3, 10, 9, 0), categoria, EixoAcademico.ENSINO,
            StatusProtocolo.AGUARDANDO_AUDITORIA, null, null, null);
    }

    private static ExtratoAluno.Certificado certificado(LocalDateTime dataEnvio, String categoria, EixoAcademico eixo,
                                                       StatusProtocolo status, BigDecimal horas, String avaliador,
                                                       String justificativa) {
        return new ExtratoAluno.Certificado(dataEnvio, categoria, eixo, status, horas, avaliador, justificativa);
    }
}
