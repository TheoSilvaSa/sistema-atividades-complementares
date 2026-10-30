import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { API_BASE_URL } from '../config/api.config';
import { SILENCIAR_TOAST_ERRO } from '../interceptors/error.interceptor';
import { TokenResponse } from '../models/dto';
import { AuthService } from './auth.service';
import { UsuarioService } from './usuario.service';

describe('UsuarioService', () => {
  let service: UsuarioService;
  let httpMock: HttpTestingController;
  let authService: AuthService;

  const resposta: TokenResponse = {
    accessToken: 'token-novo',
    tokenType: 'Bearer',
    expiresInMs: 3_600_000,
    trocaSenhaObrigatoria: false,
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(UsuarioService);
    httpMock = TestBed.inject(HttpTestingController);
    authService = TestBed.inject(AuthService);
    spyOn(authService, 'atualizarSessao');
  });

  afterEach(() => httpMock.verify());

  it('envia PUT para a rota do usuário autenticado, sem toast de erro do interceptor', () => {
    service.alterarSenha({ senhaAtual: 'antiga', novaSenha: 'novaSenha1' }).subscribe();

    const req = httpMock.expectOne(`${API_BASE_URL}/usuarios/me/senha`);
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ senhaAtual: 'antiga', novaSenha: 'novaSenha1' });
    expect(req.request.context.get(SILENCIAR_TOAST_ERRO)).toBeTrue();
    req.flush(resposta);
  });

  it('substitui o token da sessão pelo devolvido na troca', () => {
    let recebida: TokenResponse | undefined;
    service.alterarSenha({ senhaAtual: 'antiga', novaSenha: 'novaSenha1' }).subscribe((r) => (recebida = r));

    httpMock.expectOne(`${API_BASE_URL}/usuarios/me/senha`).flush(resposta);

    expect(authService.atualizarSessao).toHaveBeenCalledOnceWith(resposta);
    expect(recebida).toEqual(resposta);
  });

  it('não mexe na sessão quando a troca falha', () => {
    service.alterarSenha({ senhaAtual: 'errada', novaSenha: 'novaSenha1' }).subscribe({ error: () => undefined });

    httpMock
      .expectOne(`${API_BASE_URL}/usuarios/me/senha`)
      .flush({ status: 422, detail: 'Senha atual incorreta.' }, { status: 422, statusText: 'Unprocessable Entity' });

    expect(authService.atualizarSessao).not.toHaveBeenCalled();
  });
});
