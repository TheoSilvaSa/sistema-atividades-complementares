import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { Role } from '../models/enums';
import { AuthService } from './auth.service';

const STORAGE_KEY = 'tcc_auth_token';
const STORAGE_KEY_TROCA_SENHA = 'tcc_troca_senha';

function token(role: Role = Role.ROLE_ALUNO): string {
  const exp = Math.floor((Date.now() + 3_600_000) / 1000);
  const payload = btoa(JSON.stringify({ sub: 'usuario@teste.com', role, iat: 0, exp }))
    .replace(/=+$/, '')
    .replace(/\+/g, '-')
    .replace(/\//g, '_');
  return `cabecalho.${payload}.assinatura`;
}

describe('AuthService (troca de senha obrigatória)', () => {
  function criar(): AuthService {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    return TestBed.inject(AuthService);
  }

  function logar(service: AuthService, trocaSenhaObrigatoria: boolean): void {
    service.loginAluno({ email: 'usuario@teste.com', senha: 'senha123' }).subscribe();
    TestBed.inject(HttpTestingController)
      .expectOne((req) => req.url.endsWith('/auth/login'))
      .flush({ accessToken: token(), tokenType: 'Bearer', expiresInMs: 3_600_000, trocaSenhaObrigatoria });
  }

  afterEach(() => {
    localStorage.removeItem(STORAGE_KEY);
    localStorage.removeItem(STORAGE_KEY_TROCA_SENHA);
  });

  it('guarda a troca obrigatória informada pelo login', () => {
    const service = criar();

    logar(service, true);

    expect(service.trocaSenhaObrigatoria()).toBeTrue();
    expect(localStorage.getItem(STORAGE_KEY_TROCA_SENHA)).toBe('true');
  });

  it('login sem troca obrigatória limpa uma flag que tenha sobrado', () => {
    localStorage.setItem(STORAGE_KEY_TROCA_SENHA, 'true');
    const service = criar();

    logar(service, false);

    expect(service.trocaSenhaObrigatoria()).toBeFalse();
    expect(localStorage.getItem(STORAGE_KEY_TROCA_SENHA)).toBeNull();
  });

  it('recupera a flag ao recarregar a página (F5) com a sessão guardada', () => {
    localStorage.setItem(STORAGE_KEY, token());
    localStorage.setItem(STORAGE_KEY_TROCA_SENHA, 'true');

    expect(criar().trocaSenhaObrigatoria()).toBeTrue();
  });

  it('ignora a flag guardada sem token', () => {
    localStorage.setItem(STORAGE_KEY_TROCA_SENHA, 'true');

    expect(criar().trocaSenhaObrigatoria()).toBeFalse();
  });

  it('concluirTrocaSenha desliga a flag e mantém a sessão', () => {
    localStorage.setItem(STORAGE_KEY, token());
    localStorage.setItem(STORAGE_KEY_TROCA_SENHA, 'true');
    const service = criar();

    service.concluirTrocaSenha();

    expect(service.trocaSenhaObrigatoria()).toBeFalse();
    expect(localStorage.getItem(STORAGE_KEY_TROCA_SENHA)).toBeNull();
    expect(service.getToken()).not.toBeNull();
  });

  it('atualizarSessao substitui o token em uso e desliga a troca pendente', () => {
    localStorage.setItem(STORAGE_KEY, token(Role.ROLE_COORDENADOR));
    localStorage.setItem(STORAGE_KEY_TROCA_SENHA, 'true');
    const service = criar();
    const tokenNovo = `${token(Role.ROLE_COORDENADOR)}-nova`;

    service.atualizarSessao({ accessToken: tokenNovo, tokenType: 'Bearer', expiresInMs: 3_600_000, trocaSenhaObrigatoria: false });

    expect(service.getToken()).toBe(tokenNovo);
    expect(service.role()).toBe(Role.ROLE_COORDENADOR);
    expect(service.autenticado()).toBeTrue();
    expect(service.trocaSenhaObrigatoria()).toBeFalse();
    expect(localStorage.getItem(STORAGE_KEY_TROCA_SENHA)).toBeNull();
  });

  it('logout limpa token e flag', () => {
    localStorage.setItem(STORAGE_KEY, token());
    const service = criar();
    service.exigirTrocaSenha();

    service.logout();

    expect(service.trocaSenhaObrigatoria()).toBeFalse();
    expect(localStorage.getItem(STORAGE_KEY_TROCA_SENHA)).toBeNull();
    expect(service.getToken()).toBeNull();
  });
});
