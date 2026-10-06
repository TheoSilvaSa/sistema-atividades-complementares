package br.edu.tcc.atividades.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import br.edu.tcc.atividades.service.extrato.ArquivoGerado;

final class RespostaArquivo {

    private RespostaArquivo() {
    }

    static ResponseEntity<byte[]> pdf(ArquivoGerado arquivo) {
        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_PDF)
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(arquivo.nomeArquivo()).build().toString())
            .cacheControl(CacheControl.noStore())
            .body(arquivo.conteudo());
    }
}
