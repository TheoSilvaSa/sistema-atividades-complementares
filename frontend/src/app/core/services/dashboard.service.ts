import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { API_BASE_URL } from '../config/api.config';
import { DashboardAlunoResponse, DashboardCoordenadorResponse } from '../models/dto';

@Injectable({ providedIn: 'root' })
export class DashboardService {
  constructor(private readonly http: HttpClient) {}

  dashboardAluno(): Observable<DashboardAlunoResponse> {
    return this.http.get<DashboardAlunoResponse>(`${API_BASE_URL}/aluno/dashboard`);
  }

  dashboardCoordenador(): Observable<DashboardCoordenadorResponse> {
    return this.http.get<DashboardCoordenadorResponse>(`${API_BASE_URL}/coordenacao/dashboard`);
  }
}
