package br.edu.tcc.atividades.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.edu.tcc.atividades.dto.request.AtivarCategoriaRequest;
import br.edu.tcc.atividades.dto.request.CategoriaRequest;
import br.edu.tcc.atividades.dto.response.CategoriaResponse;
import br.edu.tcc.atividades.service.CategoriaAtividadeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/coordenacao/categorias")
@RequiredArgsConstructor
public class CategoriaController {

    private final CategoriaAtividadeService categoriaAtividadeService;

    @GetMapping
    public ResponseEntity<List<CategoriaResponse>> listar() {
        return ResponseEntity.ok(categoriaAtividadeService.listar());
    }

    @GetMapping("/ativas")
    public ResponseEntity<List<CategoriaResponse>> listarAtivas() {
        return ResponseEntity.ok(categoriaAtividadeService.listarAtivas());
    }

    @PostMapping
    public ResponseEntity<CategoriaResponse> criar(@Valid @RequestBody CategoriaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(categoriaAtividadeService.criar(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<CategoriaResponse> atualizar(@PathVariable Long id, @Valid @RequestBody CategoriaRequest request) {
        return ResponseEntity.ok(categoriaAtividadeService.atualizar(id, request));
    }

    @PatchMapping("/{id}/ativa")
    public ResponseEntity<CategoriaResponse> alterarStatusAtiva(@PathVariable Long id,
                                                                  @Valid @RequestBody AtivarCategoriaRequest request) {
        return ResponseEntity.ok(categoriaAtividadeService.alterarStatusAtiva(id, request.ativa()));
    }
}
