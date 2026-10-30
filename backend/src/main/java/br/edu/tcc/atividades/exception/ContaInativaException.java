package br.edu.tcc.atividades.exception;

/**
 * Login de conta inativa. Só é lançada depois de a senha ser aprovada, para quem não sabe a senha não descobrir
 * que a conta existe.
 */
public class ContaInativaException extends RuntimeException {

    public ContaInativaException() {
        super("Conta inativa.");
    }
}
