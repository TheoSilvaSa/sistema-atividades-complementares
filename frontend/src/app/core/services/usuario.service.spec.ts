import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { API_BASE_URL } from '../config/api.config';
import { SILENCIAR_TOAST_ERRO } from '../interceptors/error.interceptor';
import { UsuarioService } from './usuario.service';

describe('UsuarioService', () => {
  let service: UsuarioService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(UsuarioService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('envia PUT para a rota do usuário autenticado, sem toast de erro do interceptor', () => {
    service.alterarSenha({ senhaAtual: 'antiga', novaSenha: 'novaSenha1' }).subscribe();

    const req = httpMock.expectOne(`${API_BASE_URL}/usuarios/me/senha`);
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ senhaAtual: 'antiga', novaSenha: 'novaSenha1' });
    expect(req.request.context.get(SILENCIAR_TOAST_ERRO)).toBeTrue();
    req.flush(null, { status: 204, statusText: 'No Content' });
  });
});
