import { HttpClient, HttpContext } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { EMPTY, Observable, catchError, tap } from 'rxjs';

import { API_BASE_URL } from '../config/api.config';
import { SILENCIAR_TOAST_ERRO } from '../interceptors/error.interceptor';
import { ContagemNotificacoesResponse, MarcacaoNotificacoesResponse, NotificacaoResponse } from '../models/dto';

export const LIMITE_NOTIFICACOES_RECENTES = 10;

/** Notificações de mudança de status do aluno (RF14). Não confundir com o NotificationService, que exibe toasts. */
@Injectable({ providedIn: 'root' })
export class NotificacoesAlunoService {
  private readonly baseUrl = `${API_BASE_URL}/aluno/notificacoes`;
  private readonly http = inject(HttpClient);

  private readonly _naoLidas = signal(0);
  private readonly _recentes = signal<NotificacaoResponse[]>([]);
  readonly naoLidas = this._naoLidas.asReadonly();
  readonly recentes = this._recentes.asReadonly();

  atualizarContagem(): Observable<ContagemNotificacoesResponse> {
    const context = new HttpContext().set(SILENCIAR_TOAST_ERRO, true);
    return this.http
      .get<ContagemNotificacoesResponse>(`${this.baseUrl}/nao-lidas/contagem`, { context })
      .pipe(tap((resposta) => this._naoLidas.set(resposta.naoLidas)));
  }

  sincronizarContagem(): void {
    this.atualizarContagem()
      .pipe(catchError(() => EMPTY))
      .subscribe();
  }

  carregarRecentes(): Observable<NotificacaoResponse[]> {
    return this.http
      .get<NotificacaoResponse[]>(this.baseUrl, { params: { limite: LIMITE_NOTIFICACOES_RECENTES } })
      .pipe(tap((notificacoes) => this._recentes.set(notificacoes)));
  }

  marcarComoLida(id: number): Observable<void> {
    return this.http.patch<void>(`${this.baseUrl}/${id}/lida`, null).pipe(
      tap(() => {
        const eraNaoLida = this._recentes().some((n) => n.id === id && !n.lida);
        this._recentes.update((lista) => lista.map((n) => (n.id === id ? { ...n, lida: true } : n)));
        if (eraNaoLida) {
          this._naoLidas.update((total) => Math.max(total - 1, 0));
        }
      }),
    );
  }

  marcarTodasComoLidas(): Observable<MarcacaoNotificacoesResponse> {
    return this.http.patch<MarcacaoNotificacoesResponse>(`${this.baseUrl}/lidas`, null).pipe(
      tap(() => {
        this._recentes.update((lista) => lista.map((n) => ({ ...n, lida: true })));
        this._naoLidas.set(0);
      }),
    );
  }

  limpar(): void {
    this._naoLidas.set(0);
    this._recentes.set([]);
  }
}
