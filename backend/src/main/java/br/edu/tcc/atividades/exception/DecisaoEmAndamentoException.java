package br.edu.tcc.atividades.exception;

public class DecisaoEmAndamentoException extends RuntimeException {

    public static final String CODIGO = "DECISAO_EM_ANDAMENTO";

    private static final String MENSAGEM =
        "Outra decisão deste aluno está em andamento. Tente novamente em instantes.";

    public DecisaoEmAndamentoException(Throwable causa) {
        super(MENSAGEM, causa);
    }
}
