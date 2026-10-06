import { HttpClient, HttpContext, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, map, throwError } from 'rxjs';

import { API_BASE_URL } from '../config/api.config';
import { SILENCIAR_TOAST_ERRO } from '../interceptors/error.interceptor';
import { nomeArquivoDoContentDisposition } from '../../shared/utils/arquivo.util';
import { DownloadArquivoService } from './download-arquivo.service';
import { NotificationService } from './notification.service';

export const NOME_PADRAO_EXTRATO = 'extrato.pdf';

/** Baixa o extrato em PDF (RF13). O corpo de erro chega como Blob, então o toast genérico do interceptor é silenciado. */
@Injectable({ providedIn: 'root' })
export class ExtratoService {
  private readonly http = inject(HttpClient);
  private readonly downloadArquivo = inject(DownloadArquivoService);
  private readonly notification = inject(NotificationService);

  baixarMeuExtrato(): Observable<void> {
    return this.baixar(`${API_BASE_URL}/aluno/extrato`);
  }

  baixarExtratoDoAluno(alunoId: number): Observable<void> {
    return this.baixar(`${API_BASE_URL}/coordenacao/alunos/${alunoId}/extrato`);
  }

  private baixar(url: string): Observable<void> {
    const context = new HttpContext().set(SILENCIAR_TOAST_ERRO, true);
    return this.http.get(url, { responseType: 'blob', observe: 'response', context }).pipe(
      map((resposta) => {
        const nome = nomeArquivoDoContentDisposition(resposta.headers.get('Content-Disposition'), NOME_PADRAO_EXTRATO);
        this.downloadArquivo.salvar(resposta.body ?? new Blob(), nome);
      }),
      catchError((erro: HttpErrorResponse) => {
        if (erro.status !== 401) {
          this.notification.erro('Não foi possível gerar o extrato. Tente novamente.');
        }
        return throwError(() => erro);
      }),
    );
  }
}
