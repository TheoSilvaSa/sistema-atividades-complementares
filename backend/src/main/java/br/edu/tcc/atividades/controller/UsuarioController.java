package br.edu.tcc.atividades.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.edu.tcc.atividades.dto.request.AlterarSenhaRequest;
import br.edu.tcc.atividades.dto.response.TokenResponse;
import br.edu.tcc.atividades.service.UsuarioService;
import br.edu.tcc.atividades.web.IpOrigem;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/usuarios/me")
@RequiredArgsConstructor
public class UsuarioController {

    private final UsuarioService usuarioService;

    @PutMapping("/senha")
    public ResponseEntity<TokenResponse> alterarSenha(@Valid @RequestBody AlterarSenhaRequest request,
                                                      Authentication authentication, HttpServletRequest httpRequest) {
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(usuarioService.alterarSenha(authentication.getName(), request, IpOrigem.de(httpRequest)));
    }
}
