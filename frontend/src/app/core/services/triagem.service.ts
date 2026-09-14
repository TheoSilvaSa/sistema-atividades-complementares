import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { API_BASE_URL } from '../config/api.config';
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

  decidir(protocoloId: number, request: DecisaoAuditoriaRequest): Observable<ProtocoloResponse> {
    return this.http.post<ProtocoloResponse>(`${this.baseUrl}/protocolos/${protocoloId}/decisao`, request);
  }

  simularRecalculo(protocoloId: number, request: SimulacaoRecalculoRequest): Observable<SugestaoAproveitamentoResponse> {
    return this.http.post<SugestaoAproveitamentoResponse>(
      `${this.baseUrl}/protocolos/${protocoloId}/simular-recalculo`,
      request,
    );
  }
}
