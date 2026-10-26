package br.edu.tcc.atividades.web;

import org.springframework.util.StringUtils;

import jakarta.servlet.http.HttpServletRequest;

/**
 * IP de origem da requisição para as trilhas de auditoria: primeiro valor do X-Forwarded-For, senão o endereço remoto.
 */
public final class IpOrigem {

    private IpOrigem() {
    }

    public static String de(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(forwardedFor)) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
