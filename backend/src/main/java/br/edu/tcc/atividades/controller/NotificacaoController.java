package br.edu.tcc.atividades.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.edu.tcc.atividades.dto.response.ContagemNotificacoesResponse;
import br.edu.tcc.atividades.dto.response.MarcacaoNotificacoesResponse;
import br.edu.tcc.atividades.dto.response.NotificacaoResponse;
import br.edu.tcc.atividades.service.NotificacaoService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/aluno/notificacoes")
@RequiredArgsConstructor
@Validated
public class NotificacaoController {

    private final NotificacaoService notificacaoService;

    @GetMapping
    public ResponseEntity<List<NotificacaoResponse>> listarRecentes(
            Authentication authentication,
            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "Limite deve ser no mínimo 1")
            @Max(value = 50, message = "Limite deve ser no máximo 50") int limite) {
        return ResponseEntity.ok(notificacaoService.listarRecentes(authentication.getName(), limite));
    }

    @GetMapping("/nao-lidas/contagem")
    public ResponseEntity<ContagemNotificacoesResponse> contarNaoLidas(Authentication authentication) {
        return ResponseEntity.ok(notificacaoService.contarNaoLidas(authentication.getName()));
    }

    @PatchMapping("/{id}/lida")
    public ResponseEntity<Void> marcarComoLida(@PathVariable Long id, Authentication authentication) {
        notificacaoService.marcarComoLida(id, authentication.getName());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/lidas")
    public ResponseEntity<MarcacaoNotificacoesResponse> marcarTodasComoLidas(Authentication authentication) {
        return ResponseEntity.ok(notificacaoService.marcarTodasComoLidas(authentication.getName()));
    }
}
