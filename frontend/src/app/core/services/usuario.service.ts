import { HttpClient, HttpContext } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, tap } from 'rxjs';

import { API_BASE_URL } from '../config/api.config';
import { SILENCIAR_TOAST_ERRO } from '../interceptors/error.interceptor';
import { AlterarSenhaRequest, TokenResponse } from '../models/dto';
import { AuthService } from './auth.service';

@Injectable({ providedIn: 'root' })
export class UsuarioService {
  private readonly baseUrl = `${API_BASE_URL}/usuarios/me`;

  constructor(
    private readonly http: HttpClient,
    private readonly authService: AuthService,
  ) {}

  /**
   * A troca invalida todas as sessões, inclusive a atual: o back-end devolve um token novo, que substitui o antigo.
   * Os erros aparecem no próprio formulário, por isso o interceptor não mostra toast.
   */
  alterarSenha(request: AlterarSenhaRequest): Observable<TokenResponse> {
    return this.http
      .put<TokenResponse>(`${this.baseUrl}/senha`, request, {
        context: new HttpContext().set(SILENCIAR_TOAST_ERRO, true),
      })
      .pipe(tap((resposta) => this.authService.atualizarSessao(resposta)));
  }
}
