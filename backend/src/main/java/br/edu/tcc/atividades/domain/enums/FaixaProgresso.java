package br.edu.tcc.atividades.domain.enums;

/**
 * Faixas de progresso dos alunos no painel da coordenação, pelo percentual truncado de horas aprovadas
 * sobre a carga exigida do curso. CONCLUIDO segue a mesma regra de SituacaoAluno.APTO; aluno sem curso
 * ou com carga exigida não positiva fica em SEM_CARGA_DEFINIDA.
 */
public enum FaixaProgresso {
    DE_0_A_25,
    DE_25_A_50,
    DE_50_A_75,
    DE_75_A_100,
    CONCLUIDO,
    SEM_CARGA_DEFINIDA
}
