package br.edu.tcc.atividades.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.edu.tcc.atividades.domain.enums.SituacaoAluno;
import br.edu.tcc.atividades.dto.request.CadastrarAlunoRequest;
import br.edu.tcc.atividades.dto.response.AlunoCadastradoResponse;
import br.edu.tcc.atividades.dto.response.AlunoResumoResponse;
import br.edu.tcc.atividades.dto.response.SenhaRedefinidaResponse;
import br.edu.tcc.atividades.dto.response.StatusContaResponse;
import br.edu.tcc.atividades.service.AlunoListagemService;
import br.edu.tcc.atividades.service.CadastroAlunoService;
import br.edu.tcc.atividades.service.ContaAlunoService;
import br.edu.tcc.atividades.service.extrato.ExtratoService;
import br.edu.tcc.atividades.web.IpOrigem;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/coordenacao/alunos")
@RequiredArgsConstructor
public class CoordenacaoAlunoController {

    private final AlunoListagemService alunoListagemService;
    private final CadastroAlunoService cadastroAlunoService;
    private final ContaAlunoService contaAlunoService;
    private final ExtratoService extratoService;

    @GetMapping
    public ResponseEntity<Page<AlunoResumoResponse>> listar(
            @RequestParam(required = false) String termoBusca,
            @RequestParam(required = false) SituacaoAluno situacao,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(alunoListagemService.listar(termoBusca, situacao, pageable));
    }

    @PostMapping
    public ResponseEntity<AlunoCadastradoResponse> cadastrar(@Valid @RequestBody CadastrarAlunoRequest request,
                                                             Authentication authentication,
                                                             HttpServletRequest httpRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .cacheControl(CacheControl.noStore())
            .body(cadastroAlunoService.cadastrar(request, authentication.getName(), IpOrigem.de(httpRequest)));
    }

    @PostMapping("/{alunoId}/redefinir-senha")
    public ResponseEntity<SenhaRedefinidaResponse> redefinirSenha(@PathVariable Long alunoId, Authentication authentication,
                                                                  HttpServletRequest httpRequest) {
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(contaAlunoService.redefinirSenha(alunoId, authentication.getName(), IpOrigem.de(httpRequest)));
    }

    @PostMapping("/{alunoId}/inativar")
    public ResponseEntity<StatusContaResponse> inativar(@PathVariable Long alunoId, Authentication authentication,
                                                        HttpServletRequest httpRequest) {
        return ResponseEntity.ok(contaAlunoService.inativar(alunoId, authentication.getName(), IpOrigem.de(httpRequest)));
    }

    @PostMapping("/{alunoId}/reativar")
    public ResponseEntity<StatusContaResponse> reativar(@PathVariable Long alunoId, Authentication authentication,
                                                        HttpServletRequest httpRequest) {
        return ResponseEntity.ok(contaAlunoService.reativar(alunoId, authentication.getName(), IpOrigem.de(httpRequest)));
    }

    @GetMapping("/{alunoId}/extrato")
    public ResponseEntity<byte[]> extrato(@PathVariable Long alunoId, Authentication authentication,
                                          HttpServletRequest httpRequest) {
        return RespostaArquivo.pdf(extratoService.exportarPdf(alunoId, authentication.getName(), IpOrigem.de(httpRequest)));
    }

    @GetMapping("/{alunoId}/extrato/csv")
    public ResponseEntity<byte[]> extratoCsv(@PathVariable Long alunoId, Authentication authentication,
                                             HttpServletRequest httpRequest) {
        return RespostaArquivo.csv(extratoService.exportarCsv(alunoId, authentication.getName(), IpOrigem.de(httpRequest)));
    }
}
