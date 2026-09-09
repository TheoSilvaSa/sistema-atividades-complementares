import { HttpClient, HttpEvent, HttpRequest } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { API_BASE_URL } from '../config/api.config';
import { CategoriaResponse, DocumentoResponse, ProtocoloResponse, UploadCertificadoRequest } from '../models/dto';

@Injectable({ providedIn: 'root' })
export class CertificadoService {
  private readonly baseUrl = `${API_BASE_URL}/aluno/certificados`;

  constructor(private readonly http: HttpClient) {}

  listarCategoriasAtivas(): Observable<CategoriaResponse[]> {
    return this.http.get<CategoriaResponse[]>(`${API_BASE_URL}/aluno/categorias`);
  }

  enviar(arquivo: File, categoriaId: number): Observable<HttpEvent<ProtocoloResponse>> {
    const dados: UploadCertificadoRequest = { categoriaId };

    const formData = new FormData();
    formData.append('arquivo', arquivo);
    formData.append('dados', new Blob([JSON.stringify(dados)], { type: 'application/json' }));

    const requisicao = new HttpRequest<FormData>('POST', this.baseUrl, formData, { reportProgress: true });
    return this.http.request<ProtocoloResponse>(requisicao);
  }

  listarHistorico(): Observable<ProtocoloResponse[]> {
    return this.http.get<ProtocoloResponse[]>(this.baseUrl);
  }

  obterDocumento(protocoloId: number): Observable<DocumentoResponse> {
    return this.http.get<DocumentoResponse>(`${this.baseUrl}/${protocoloId}/documento`);
  }
}
