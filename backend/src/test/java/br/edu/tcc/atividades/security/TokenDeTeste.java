package br.edu.tcc.atividades.security;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import br.edu.tcc.atividades.domain.enums.Role;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Token assinado com a chave da aplicação, mas emitido no passado. Sem ele, um token gerado logo antes de uma troca
 * de senha cairia no mesmo segundo do instante gravado e continuaria valendo (janela residual), deixando os testes de
 * sessão invalidada dependentes do relógio.
 */
public final class TokenDeTeste {

    private TokenDeTeste() {
    }

    public static String emitidoHa(Duration atraso, String segredo, String email, Role role) {
        return emitidoEm(Instant.now().minus(atraso), segredo, email, role);
    }

    public static String emitidoEm(Instant emitidoEm, String segredo, String email, Role role) {
        return Jwts.builder()
            .subject(email)
            .claim("role", role.name())
            .issuedAt(Date.from(emitidoEm))
            .expiration(Date.from(emitidoEm.plus(Duration.ofHours(1))))
            .signWith(Keys.hmacShaKeyFor(segredo.getBytes(StandardCharsets.UTF_8)))
            .compact();
    }
}
