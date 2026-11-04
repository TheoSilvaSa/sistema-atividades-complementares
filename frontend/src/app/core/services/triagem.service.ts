import { HttpClient, HttpContext, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, map } from 'rxjs';

import { API_BASE_URL } from '../config/api.config';
import { CODIGOS_TRATADOS_PELA_TELA, SILENCIAR_TOAST_ERRO } from '../interceptors/error.interceptor';
import {
  DecisaoAuditoriaRequest,
  ProtocoloResponse,
  SimulacaoRecalculoRequest,
  SplitScreenResponse,
  SugestaoAproveitamentoResponse,
  TriagemItemResponse,
} from '../models/dto';
import { StatusProtocolo } from '../models/enums';
import { Page } from '../models/page';
import { CODIGO_DECISAO_CONCORRENTE, CODIGO_PROTOCOLO_JA_FINALIZADO } from '../models/problem-detail';

/** Recusas de quem tentou decidir um protocolo que outro coordenador já decidiu. */
export const CODIGOS_PROTOCOLO_JA_DECIDIDO: readonly string[] = [CODIGO_DECISAO_CONCORRENTE, CODIGO_PROTOCOLO_JA_FINALIZADO];

@Injectable({ providedIn: 'root' })
export class TriagemService {
  private readonly baseUrl = `${API_BASE_URL}/coordenacao`;

  constructor(private readonly http: HttpClient) {}

  listarTriagem(
    status: StatusProtocolo[],
    page: number,
    size: number,
    categoriaId?: number,
    termoBusca?: string,
  ): Observable<Page<TriagemItemResponse>> {
    let params = new HttpParams().set('page', page).set('size', size);
    status.forEach((s) => {
      params = params.append('status', s);
    });
    if (categoriaId) {
      params = params.set('categoriaId', categoriaId);
    }
    if (termoBusca) {
      params = params.set('termoBusca', termoBusca);
    }
    return this.http.get<Page<TriagemItemResponse>>(`${this.baseUrl}/triagem`, { params });
  }

  splitScreen(protocoloId: number): Observable<SplitScreenResponse> {
    return this.http.get<SplitScreenResponse>(`${this.baseUrl}/protocolos/${protocoloId}/split-screen`);
  }

  /** Gera uma presignedUrl nova para o documento. O erro é exibido pelo chamador, por isso o toast fica silenciado. */
  renovarUrlDocumento(protocoloId: number): Observable<string> {
    const context = new HttpContext().set(SILENCIAR_TOAST_ERRO, true);
    return this.http
      .get<SplitScreenResponse>(`${this.baseUrl}/protocolos/${protocoloId}/split-screen`, { context })
      .pipe(map((dados) => dados.presignedUrl));
  }

  /** A recusa por decisão de outro coordenador é exibida pela tela de auditoria; os demais erros seguem com toast. */
  decidir(protocoloId: number, request: DecisaoAuditoriaRequest): Observable<ProtocoloResponse> {
    const context = new HttpContext().set(CODIGOS_TRATADOS_PELA_TELA, CODIGOS_PROTOCOLO_JA_DECIDIDO);
    return this.http.post<ProtocoloResponse>(`${this.baseUrl}/protocolos/${protocoloId}/decisao`, request, { context });
  }

  simularRecalculo(protocoloId: number, request: SimulacaoRecalculoRequest): Observable<SugestaoAproveitamentoResponse> {
    return this.http.post<SugestaoAproveitamentoResponse>(
      `${this.baseUrl}/protocolos/${protocoloId}/simular-recalculo`,
      request,
    );
  }
}
