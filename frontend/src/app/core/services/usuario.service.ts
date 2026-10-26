import { HttpClient, HttpContext } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { API_BASE_URL } from '../config/api.config';
import { SILENCIAR_TOAST_ERRO } from '../interceptors/error.interceptor';
import { AlterarSenhaRequest } from '../models/dto';

@Injectable({ providedIn: 'root' })
export class UsuarioService {
  private readonly baseUrl = `${API_BASE_URL}/usuarios/me`;

  constructor(private readonly http: HttpClient) {}

  /** Os erros aparecem no próprio formulário, por isso o interceptor não mostra toast. */
  alterarSenha(request: AlterarSenhaRequest): Observable<void> {
    return this.http.put<void>(`${this.baseUrl}/senha`, request, {
      context: new HttpContext().set(SILENCIAR_TOAST_ERRO, true),
    });
  }
}
