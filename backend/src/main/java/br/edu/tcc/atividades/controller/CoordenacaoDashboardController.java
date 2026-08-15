package br.edu.tcc.atividades.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.edu.tcc.atividades.dto.response.DashboardCoordenadorResponse;
import br.edu.tcc.atividades.service.CoordenacaoDashboardService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/coordenacao/dashboard")
@RequiredArgsConstructor
public class CoordenacaoDashboardController {

    private final CoordenacaoDashboardService coordenacaoDashboardService;

    @GetMapping
    public ResponseEntity<DashboardCoordenadorResponse> dashboard() {
        return ResponseEntity.ok(coordenacaoDashboardService.dashboard());
    }
}
