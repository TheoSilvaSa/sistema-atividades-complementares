package br.edu.tcc.atividades.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.dto.request.LoginRequest;
import br.edu.tcc.atividades.dto.response.TokenResponse;
import br.edu.tcc.atividades.exception.ContaInativaException;
import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final UsuarioRepository usuarioRepository;
    private final JwtTokenProvider jwtTokenProvider;

    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        authenticationManager.authenticate(
            new UsernamePasswordAuthenticationToken(request.email(), request.senha()));

        Usuario usuario = usuarioRepository.findByEmail(request.email())
            .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado: " + request.email()));
        if (!usuario.isAtivo()) {
            throw new ContaInativaException();
        }

        String token = jwtTokenProvider.gerarToken(usuario.getEmail(), usuario.getRole());

        return ResponseEntity.ok(TokenResponse.bearer(token, jwtTokenProvider.getExpirationMs(),
            usuario.isDeveTrocarSenha()));
    }
}
