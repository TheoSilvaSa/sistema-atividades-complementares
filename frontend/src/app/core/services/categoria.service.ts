import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { API_BASE_URL } from '../config/api.config';
import { AtivarCategoriaRequest, CategoriaRequest, CategoriaResponse } from '../models/dto';

@Injectable({ providedIn: 'root' })
export class CategoriaService {
  private readonly baseUrl = `${API_BASE_URL}/coordenacao/categorias`;

  constructor(private readonly http: HttpClient) {}

  listar(): Observable<CategoriaResponse[]> {
    return this.http.get<CategoriaResponse[]>(this.baseUrl);
  }

  listarAtivas(): Observable<CategoriaResponse[]> {
    return this.http.get<CategoriaResponse[]>(`${this.baseUrl}/ativas`);
  }

  criar(request: CategoriaRequest): Observable<CategoriaResponse> {
    return this.http.post<CategoriaResponse>(this.baseUrl, request);
  }

  atualizar(id: number, request: CategoriaRequest): Observable<CategoriaResponse> {
    return this.http.put<CategoriaResponse>(`${this.baseUrl}/${id}`, request);
  }

  alterarStatusAtiva(id: number, ativa: boolean): Observable<CategoriaResponse> {
    const request: AtivarCategoriaRequest = { ativa };
    return this.http.patch<CategoriaResponse>(`${this.baseUrl}/${id}/ativa`, request);
  }
}
