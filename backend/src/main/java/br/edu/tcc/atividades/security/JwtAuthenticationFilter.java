package br.edu.tcc.atividades.security;

import java.io.IOException;
import java.util.List;

import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.repository.projection.EstadoAcessoUsuario;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String HEADER_AUTORIZACAO = "Authorization";
    private static final String PREFIXO_BEARER = "Bearer ";

    private final JwtTokenProvider jwtTokenProvider;
    private final UsuarioRepository usuarioRepository;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                     @NonNull HttpServletResponse response,
                                     @NonNull FilterChain filterChain) throws ServletException, IOException {
        String token = extrairToken(request);

        if (token != null && jwtTokenProvider.validarToken(token)) {
            String email = jwtTokenProvider.getEmail(token);

            var authentication = new UsernamePasswordAuthenticationToken(
                email, null, List.of(new SimpleGrantedAuthority(autoridade(email, token))));
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

            SecurityContextHolder.getContext().setAuthentication(authentication);
        }

        filterChain.doFilter(request, response);
    }

    /** Com a senha provisória pendente, o usuário fica sem a role e só alcança a troca de senha. */
    private String autoridade(String email, String token) {
        boolean deveTrocarSenha = usuarioRepository.buscarEstadoAcesso(email)
            .map(EstadoAcessoUsuario::deveTrocarSenha)
            .orElse(false);
        return deveTrocarSenha ? TrocaSenhaObrigatoria.AUTORIDADE : jwtTokenProvider.getRole(token);
    }

    private String extrairToken(HttpServletRequest request) {
        String header = request.getHeader(HEADER_AUTORIZACAO);
        if (StringUtils.hasText(header) && header.startsWith(PREFIXO_BEARER)) {
            return header.substring(PREFIXO_BEARER.length());
        }
        return null;
    }
}
