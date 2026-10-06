package br.edu.tcc.atividades.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.edu.tcc.atividades.domain.enums.SituacaoAluno;
import br.edu.tcc.atividades.dto.response.AlunoResumoResponse;
import br.edu.tcc.atividades.service.AlunoListagemService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/coordenacao/alunos")
@RequiredArgsConstructor
public class CoordenacaoAlunoController {

    private final AlunoListagemService alunoListagemService;

    @GetMapping
    public ResponseEntity<Page<AlunoResumoResponse>> listar(
            @RequestParam(required = false) String termoBusca,
            @RequestParam(required = false) SituacaoAluno situacao,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(alunoListagemService.listar(termoBusca, situacao, pageable));
    }
}
