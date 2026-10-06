import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_BASE_URL } from '../config/api.config';
import { AlunoResumoResponse } from '../models/dto';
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
}
