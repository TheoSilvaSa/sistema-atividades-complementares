package br.edu.tcc.atividades.service.extrato;

import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.SituacaoAluno;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;

final class RotulosExtrato {

    private RotulosExtrato() {
    }

    static String rotulo(StatusProtocolo status) {
        return switch (status) {
            case ENVIADO, PROCESSANDO_OCR, AGUARDANDO_AUDITORIA, REVISAO_NECESSARIA -> "Em análise";
            case APROVADO -> "Aprovado";
            case REJEITADO -> "Rejeitado";
        };
    }

    static String rotulo(EixoAcademico eixo) {
        return switch (eixo) {
            case ENSINO -> "Ensino";
            case PESQUISA -> "Pesquisa";
            case EXTENSAO -> "Extensão";
        };
    }

    static String rotuloTeto(Integer tetoHoras) {
        return tetoHoras == null ? "Sem limite" : tetoHoras + " h";
    }

    static String rotulo(SituacaoAluno situacao) {
        return switch (situacao) {
            case APTO -> "Apto";
            case PENDENTE -> "Pendente";
        };
    }
}
