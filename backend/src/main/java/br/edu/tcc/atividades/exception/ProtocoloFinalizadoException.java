package br.edu.tcc.atividades.exception;

public class ProtocoloFinalizadoException extends RegraNegocioException {

    public static final String CODIGO = "PROTOCOLO_JA_FINALIZADO";

    private static final String MENSAGEM = "Protocolo já finalizado não permite novas decisões.";

    public ProtocoloFinalizadoException() {
        super(MENSAGEM);
    }
}
