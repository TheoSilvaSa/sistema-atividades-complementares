import { HttpClient, HttpContext, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_BASE_URL } from '../config/api.config';
import { SILENCIAR_TOAST_ERRO } from '../interceptors/error.interceptor';
import {
  AlunoCadastradoResponse,
  AlunoResumoResponse,
  CadastrarAlunoRequest,
  SenhaRedefinidaResponse,
  StatusContaResponse,
} from '../models/dto';
import { SituacaoAluno } from '../models/enums';
import { Page } from '../models/page';

@Injectable({ providedIn: 'root' })
export class AlunosCoordenacaoService {
  private readonly baseUrl = `${API_BASE_URL}/coordenacao/alunos`;
  private readonly http = inject(HttpClient);

  listar(page: number, size: number, termoBusca?: string, situacao?: SituacaoAluno): Observable<Page<AlunoResumoResponse>> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (termoBusca) {
      params = params.set('termoBusca', termoBusca);
    }
    if (situacao) {
      params = params.set('situacao', situacao);
    }
    return this.http.get<Page<AlunoResumoResponse>>(this.baseUrl, { params });
  }

  /** Os erros aparecem no próprio formulário, por isso o interceptor não mostra toast. */
  cadastrar(request: CadastrarAlunoRequest): Observable<AlunoCadastradoResponse> {
    return this.http.post<AlunoCadastradoResponse>(this.baseUrl, request, {
      context: new HttpContext().set(SILENCIAR_TOAST_ERRO, true),
    });
  }

  /** Os erros aparecem no próprio modal, por isso o interceptor não mostra toast. */
  redefinirSenha(alunoId: number): Observable<SenhaRedefinidaResponse> {
    return this.http.post<SenhaRedefinidaResponse>(`${this.baseUrl}/${alunoId}/redefinir-senha`, null, {
      context: new HttpContext().set(SILENCIAR_TOAST_ERRO, true),
    });
  }

  /** Os erros aparecem no próprio modal, por isso o interceptor não mostra toast. */
  inativar(alunoId: number): Observable<StatusContaResponse> {
    return this.http.post<StatusContaResponse>(`${this.baseUrl}/${alunoId}/inativar`, null, {
      context: new HttpContext().set(SILENCIAR_TOAST_ERRO, true),
    });
  }

  /** Os erros aparecem no próprio modal, por isso o interceptor não mostra toast. */
  reativar(alunoId: number): Observable<StatusContaResponse> {
    return this.http.post<StatusContaResponse>(`${this.baseUrl}/${alunoId}/reativar`, null, {
      context: new HttpContext().set(SILENCIAR_TOAST_ERRO, true),
    });
  }
}
