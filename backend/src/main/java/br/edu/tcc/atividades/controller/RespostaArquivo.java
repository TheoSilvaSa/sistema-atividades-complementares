package br.edu.tcc.atividades.controller;

import java.nio.charset.StandardCharsets;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import br.edu.tcc.atividades.service.extrato.ArquivoGerado;

final class RespostaArquivo {

    private static final MediaType TEXT_CSV_UTF8 = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private RespostaArquivo() {
    }

    static ResponseEntity<byte[]> pdf(ArquivoGerado arquivo) {
        return arquivo(arquivo, MediaType.APPLICATION_PDF);
    }

    static ResponseEntity<byte[]> csv(ArquivoGerado arquivo) {
        return arquivo(arquivo, TEXT_CSV_UTF8);
    }

    private static ResponseEntity<byte[]> arquivo(ArquivoGerado arquivo, MediaType tipo) {
        return ResponseEntity.ok()
            .contentType(tipo)
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(arquivo.nomeArquivo()).build().toString())
            .cacheControl(CacheControl.noStore())
            .body(arquivo.conteudo());
    }
}
