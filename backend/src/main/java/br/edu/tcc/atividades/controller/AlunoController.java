package br.edu.tcc.atividades.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import br.edu.tcc.atividades.dto.request.UploadCertificadoRequest;
import br.edu.tcc.atividades.dto.response.CategoriaResponse;
import br.edu.tcc.atividades.dto.response.DashboardAlunoResponse;
import br.edu.tcc.atividades.dto.response.DocumentoResponse;
import br.edu.tcc.atividades.dto.response.ProtocoloResponse;
import br.edu.tcc.atividades.service.AlunoDashboardService;
import br.edu.tcc.atividades.service.CategoriaAtividadeService;
import br.edu.tcc.atividades.service.CertificadoService;
import br.edu.tcc.atividades.service.extrato.ExtratoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/aluno")
@RequiredArgsConstructor
public class AlunoController {

    private final CertificadoService certificadoService;
    private final AlunoDashboardService alunoDashboardService;
    private final CategoriaAtividadeService categoriaAtividadeService;
    private final ExtratoService extratoService;

    @GetMapping("/categorias")
    public ResponseEntity<List<CategoriaResponse>> listarCategoriasAtivas() {
        return ResponseEntity.ok(categoriaAtividadeService.listarAtivas());
    }

    @PostMapping(value = "/certificados", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ProtocoloResponse> uploadCertificado(
            Authentication authentication,
            @RequestPart("arquivo") MultipartFile arquivo,
            @Valid @RequestPart("dados") UploadCertificadoRequest dados) {
        ProtocoloResponse resposta = certificadoService.submeter(authentication.getName(), dados.categoriaId(), arquivo);
        return ResponseEntity.status(HttpStatus.CREATED).body(resposta);
    }

    @GetMapping("/certificados")
    public ResponseEntity<List<ProtocoloResponse>> listarCertificados(Authentication authentication) {
        return ResponseEntity.ok(certificadoService.listarHistorico(authentication.getName()));
    }

    @GetMapping("/dashboard")
    public ResponseEntity<DashboardAlunoResponse> dashboard(Authentication authentication) {
        return ResponseEntity.ok(alunoDashboardService.dashboard(authentication.getName()));
    }

    @GetMapping("/certificados/{id}/documento")
    public ResponseEntity<DocumentoResponse> obterDocumento(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(certificadoService.obterDocumento(id, authentication.getName()));
    }

    @GetMapping("/extrato")
    public ResponseEntity<byte[]> extrato(Authentication authentication) {
        return RespostaArquivo.pdf(extratoService.exportarPdfDoAluno(authentication.getName()));
    }

    @GetMapping("/extrato/csv")
    public ResponseEntity<byte[]> extratoCsv(Authentication authentication) {
        return RespostaArquivo.csv(extratoService.exportarCsvDoAluno(authentication.getName()));
    }
}
