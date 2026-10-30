import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed, fakeAsync, flush, tick } from '@angular/core/testing';
import { Event, NavigationEnd, Router } from '@angular/router';
import { Subject } from 'rxjs';

import { Role } from '../models/enums';
import { CODIGO_CONTA_INATIVA, CODIGO_SESSAO_EXPIRADA } from '../models/problem-detail';
import { AuthService } from './auth.service';
import { NotificationService } from './notification.service';
import { MENSAGEM_CONTA_INATIVA, MENSAGEM_SESSAO_EXPIRADA, MENSAGEM_SESSAO_INVALIDADA, SessaoService } from './sessao.service';

const STORAGE_KEY = 'tcc_auth_token';

function tokenQueExpiraEm(msAPartirDeAgora: number, role: Role = Role.ROLE_ALUNO): string {
  const exp = Math.floor((Date.now() + msAPartirDeAgora) / 1000);
  const payload = btoa(JSON.stringify({ sub: 'usuario@teste.com', role, iat: 0, exp }))
    .replace(/=+$/, '')
    .replace(/\+/g, '-')
    .replace(/\//g, '_');
  return `cabecalho.${payload}.assinatura`;
}

describe('SessaoService', () => {
  let eventos: Subject<Event>;
  let router: jasmine.SpyObj<Router>;
  let notification: jasmine.SpyObj<NotificationService>;
  let authService: AuthService;
  let sessaoService: SessaoService;

  function iniciar(token: string | null, urlAtual = '/aluno/dashboard'): void {
    if (token !== null) {
      localStorage.setItem(STORAGE_KEY, token);
    }
    eventos = new Subject();
    router = jasmine.createSpyObj<Router>('Router', ['navigate'], { url: urlAtual, events: eventos });
    notification = jasmine.createSpyObj<NotificationService>('NotificationService', ['erro']);

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: Router, useValue: router },
        { provide: NotificationService, useValue: notification },
      ],
    });
    authService = TestBed.inject(AuthService);
    sessaoService = TestBed.inject(SessaoService);
  }

  function navegar(url: string): void {
    eventos.next(new NavigationEnd(1, url, url));
  }

  function mudarVisibilidade(oculta: boolean): void {
    spyOnProperty(document, 'hidden').and.returnValue(oculta);
    document.dispatchEvent(new Event('visibilitychange'));
  }

  afterEach(() => localStorage.removeItem(STORAGE_KEY));

  it('encerra a sessão do aluno quando o token expira, com o aviso e o login do aluno', fakeAsync(() => {
    iniciar(tokenQueExpiraEm(60_000));
    navegar('/aluno/dashboard');

    tick(55_000);
    expect(notification.erro).not.toHaveBeenCalled();
    expect(authService.getToken()).not.toBeNull();

    tick(5_000);
    expect(authService.getToken()).toBeNull();
    expect(authService.usuarioAtual()).toBeNull();
    expect(notification.erro).toHaveBeenCalledOnceWith(MENSAGEM_SESSAO_EXPIRADA);
    expect(router.navigate).toHaveBeenCalledOnceWith(['/login']);
  }));

  it('leva o coordenador ao login da coordenação quando o token expira', fakeAsync(() => {
    iniciar(tokenQueExpiraEm(60_000, Role.ROLE_COORDENADOR), '/coordenacao/triagem');
    navegar('/coordenacao/triagem');

    tick(60_000);

    expect(router.navigate).toHaveBeenCalledOnceWith(['/coordenacao/login']);
  }));

  it('mantém o token vencido ao abrir o app e o encerra na primeira navegação, com o aviso', fakeAsync(() => {
    iniciar(tokenQueExpiraEm(-60_000, Role.ROLE_COORDENADOR), '/login');

    expect(authService.autenticado()).toBeFalse();
    expect(authService.role()).toBe(Role.ROLE_COORDENADOR);
    expect(notification.erro).not.toHaveBeenCalled();

    navegar('/login');

    expect(authService.getToken()).toBeNull();
    expect(notification.erro).toHaveBeenCalledOnceWith(MENSAGEM_SESSAO_EXPIRADA);
    expect(router.navigate).toHaveBeenCalledOnceWith(['/coordenacao/login']);
  }));

  it('descarta ao abrir o app um token que não pode ser lido', () => {
    iniciar('token-invalido');

    expect(authService.usuarioAtual()).toBeNull();
    expect(localStorage.getItem(STORAGE_KEY)).toBeNull();
  });

  it('não avisa nada depois de um logout manual', fakeAsync(() => {
    iniciar(tokenQueExpiraEm(60_000));
    navegar('/aluno/dashboard');

    authService.logout();
    navegar('/login');
    tick(120_000);

    expect(notification.erro).not.toHaveBeenCalled();
    expect(router.navigate).not.toHaveBeenCalled();
  }));

  it('encerra a sessão ao voltar para uma aba cujo timer foi atrasado pelo navegador', fakeAsync(() => {
    const expiraEm = Date.now() + 60_000;
    iniciar(tokenQueExpiraEm(60_000));
    navegar('/aluno/dashboard');

    spyOn(Date, 'now').and.returnValue(expiraEm + 1_000);
    mudarVisibilidade(false);

    expect(notification.erro).toHaveBeenCalledOnceWith(MENSAGEM_SESSAO_EXPIRADA);
    expect(router.navigate).toHaveBeenCalledOnceWith(['/login']);
  }));

  it('não confere a sessão quando a aba fica oculta', fakeAsync(() => {
    const expiraEm = Date.now() + 60_000;
    iniciar(tokenQueExpiraEm(60_000));
    navegar('/aluno/dashboard');

    spyOn(Date, 'now').and.returnValue(expiraEm + 1_000);
    mudarVisibilidade(true);

    expect(notification.erro).not.toHaveBeenCalled();
    flush();
  }));

  it('avisa uma única vez quando o timer e um 401 encerram a sessão juntos', fakeAsync(() => {
    iniciar(tokenQueExpiraEm(60_000));
    navegar('/aluno/dashboard');

    tick(60_000);
    sessaoService.expirar();

    expect(notification.erro).toHaveBeenCalledTimes(1);
    expect(router.navigate).toHaveBeenCalledTimes(1);
  }));

  describe('expirar com código', () => {
    it('com SESSAO_EXPIRADA, encerra sem toast e guarda o aviso para o login, que o lê uma única vez', () => {
      iniciar(tokenQueExpiraEm(60_000));

      sessaoService.expirar(CODIGO_SESSAO_EXPIRADA);

      expect(authService.getToken()).toBeNull();
      expect(notification.erro).not.toHaveBeenCalled();
      expect(router.navigate).toHaveBeenCalledOnceWith(['/login']);
      expect(sessaoService.consumirAvisoLogin()).toBe(MENSAGEM_SESSAO_INVALIDADA);
      expect(sessaoService.consumirAvisoLogin()).toBeNull();
    });

    it('com CONTA_INATIVA, encerra sem toast e guarda o aviso de conta desativada', () => {
      iniciar(tokenQueExpiraEm(60_000));

      sessaoService.expirar(CODIGO_CONTA_INATIVA);

      expect(notification.erro).not.toHaveBeenCalled();
      expect(router.navigate).toHaveBeenCalledOnceWith(['/login']);
      expect(sessaoService.consumirAvisoLogin()).toBe(MENSAGEM_CONTA_INATIVA);
    });

    it('com código desconhecido, mantém o toast de sessão expirada e não guarda aviso', () => {
      iniciar(tokenQueExpiraEm(60_000));

      sessaoService.expirar('OUTRO_CODIGO');

      expect(notification.erro).toHaveBeenCalledOnceWith(MENSAGEM_SESSAO_EXPIRADA);
      expect(sessaoService.consumirAvisoLogin()).toBeNull();
    });

    it('não guarda aviso depois do logout', () => {
      iniciar(null);

      sessaoService.expirar(CODIGO_SESSAO_EXPIRADA);

      expect(sessaoService.consumirAvisoLogin()).toBeNull();
      expect(router.navigate).not.toHaveBeenCalled();
    });
  });

  describe('exigirTrocaSenha', () => {
    afterEach(() => localStorage.removeItem('tcc_troca_senha'));

    it('liga a flag e leva à tela de troca, sem toast e sem encerrar a sessão', () => {
      iniciar(tokenQueExpiraEm(60_000));

      sessaoService.exigirTrocaSenha();

      expect(authService.trocaSenhaObrigatoria()).toBeTrue();
      expect(authService.getToken()).not.toBeNull();
      expect(router.navigate).toHaveBeenCalledOnceWith(['/trocar-senha']);
      expect(notification.erro).not.toHaveBeenCalled();
    });

    it('não navega de novo quando já está na tela de troca', () => {
      iniciar(tokenQueExpiraEm(60_000), '/trocar-senha');

      sessaoService.exigirTrocaSenha();

      expect(router.navigate).not.toHaveBeenCalled();
    });

    it('não faz nada depois do logout', () => {
      iniciar(null);

      sessaoService.exigirTrocaSenha();

      expect(authService.trocaSenhaObrigatoria()).toBeFalse();
      expect(router.navigate).not.toHaveBeenCalled();
    });
  });

  it('agenda de novo o encerramento quando o usuário faz login depois da expiração', fakeAsync(() => {
    iniciar(tokenQueExpiraEm(60_000));
    navegar('/aluno/dashboard');
    tick(60_000);
    navegar('/login');

    authService.loginAluno({ email: 'usuario@teste.com', senha: 'senha123' }).subscribe();
    TestBed.inject(HttpTestingController)
      .expectOne((req) => req.url.endsWith('/auth/login'))
      .flush({ accessToken: tokenQueExpiraEm(30_000), tokenType: 'Bearer', expiresInMs: 30_000 });
    navegar('/aluno/dashboard');
    tick(25_000);
    expect(notification.erro).toHaveBeenCalledTimes(1);

    tick(5_000);
    expect(notification.erro).toHaveBeenCalledTimes(2);
    expect(router.navigate).toHaveBeenCalledTimes(2);
  }));
});
