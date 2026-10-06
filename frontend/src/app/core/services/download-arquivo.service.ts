import { DOCUMENT } from '@angular/common';
import { Injectable, inject } from '@angular/core';

@Injectable({ providedIn: 'root' })
export class DownloadArquivoService {
  private readonly documento = inject(DOCUMENT);

  salvar(conteudo: Blob, nomeArquivo: string): void {
    const url = URL.createObjectURL(conteudo);
    const link = this.documento.createElement('a');
    link.href = url;
    link.download = nomeArquivo;
    link.style.display = 'none';
    this.documento.body.appendChild(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(url));
  }
}
