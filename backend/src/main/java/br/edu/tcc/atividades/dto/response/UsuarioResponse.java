package br.edu.tcc.atividades.dto.response;

import br.edu.tcc.atividades.domain.enums.Role;

public record UsuarioResponse(
    Long id,
    String nome,
    String email,
    Role role,
    String matricula
) {
}
