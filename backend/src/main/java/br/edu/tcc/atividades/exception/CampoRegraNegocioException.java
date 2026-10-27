package br.edu.tcc.atividades.exception;

import lombok.Getter;

/**
 * Regra de negócio violada por um campo específico do corpo: responde 422 com o mesmo mapa errors do 400,
 * para o front-end mostrar a mensagem junto ao campo.
 */
@Getter
public class CampoRegraNegocioException extends RegraNegocioException {

    private final String campo;

    public CampoRegraNegocioException(String campo, String message) {
        super(message);
        this.campo = campo;
    }
}
