import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { API_BASE_URL } from '../config/api.config';
import { CursoRequest, CursoResponse } from '../models/dto';

@Injectable({ providedIn: 'root' })
export class CursoService {
  private readonly baseUrl = `${API_BASE_URL}/coordenacao/cursos`;

  constructor(private readonly http: HttpClient) {}

  listar(): Observable<CursoResponse[]> {
    return this.http.get<CursoResponse[]>(this.baseUrl);
  }

  criar(request: CursoRequest): Observable<CursoResponse> {
    return this.http.post<CursoResponse>(this.baseUrl, request);
  }

  atualizar(id: number, request: CursoRequest): Observable<CursoResponse> {
    return this.http.put<CursoResponse>(`${this.baseUrl}/${id}`, request);
  }
}
