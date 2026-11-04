package br.edu.tcc.atividades.exception;

public class DecisaoConcorrenteException extends RuntimeException {

    public static final String CODIGO = "DECISAO_CONCORRENTE";

    private static final String MENSAGEM =
        "Este certificado acabou de ser decidido por outro coordenador. Recarregue a página.";

    public DecisaoConcorrenteException(Throwable causa) {
        super(MENSAGEM, causa);
    }
}
