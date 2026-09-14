package br.edu.tcc.atividades.controller;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.dto.request.DecisaoAuditoriaRequest;
import br.edu.tcc.atividades.dto.request.SimulacaoRecalculoRequest;
import br.edu.tcc.atividades.dto.response.ProtocoloResponse;
import br.edu.tcc.atividades.dto.response.SplitScreenResponse;
import br.edu.tcc.atividades.dto.response.SugestaoAproveitamentoResponse;
import br.edu.tcc.atividades.dto.response.TriagemItemResponse;
import br.edu.tcc.atividades.service.ProtocoloTriagemService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/coordenacao")
@RequiredArgsConstructor
public class CoordenacaoProtocoloController {

    private final ProtocoloTriagemService protocoloTriagemService;

    @GetMapping("/triagem")
    public ResponseEntity<Page<TriagemItemResponse>> triagem(
            @RequestParam(required = false) List<StatusProtocolo> status,
            @RequestParam(required = false) Long categoriaId,
            @RequestParam(required = false) String termoBusca,
            @PageableDefault(size = 20, sort = "dataEnvio") Pageable pageable) {
        return ResponseEntity.ok(protocoloTriagemService.listarTriagem(status, categoriaId, termoBusca, pageable));
    }

    @GetMapping("/protocolos/{id}/split-screen")
    public ResponseEntity<SplitScreenResponse> splitScreen(@PathVariable Long id) {
        return ResponseEntity.ok(protocoloTriagemService.splitScreen(id));
    }

    @PostMapping("/protocolos/{id}/decisao")
    public ResponseEntity<ProtocoloResponse> decidir(
            @PathVariable Long id,
            @Valid @RequestBody DecisaoAuditoriaRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(protocoloTriagemService.decidir(id, request, authentication.getName(), httpRequest));
    }

    @PostMapping("/protocolos/{id}/simular-recalculo")
    public ResponseEntity<SugestaoAproveitamentoResponse> simularRecalculo(
            @PathVariable Long id,
            @Valid @RequestBody SimulacaoRecalculoRequest request) {
        return ResponseEntity.ok(protocoloTriagemService.simularRecalculo(id, request));
    }
}
