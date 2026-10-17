import { HttpClient, HttpContext, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { EMPTY } from 'rxjs';

import { Role } from '../models/enums';
import { AuthService } from '../services/auth.service';
import { NotificationService } from '../services/notification.service';
import { MENSAGEM_SESSAO_EXPIRADA } from '../services/sessao.service';
import { SILENCIAR_TOAST_ERRO, errorInterceptor } from './error.interceptor';

describe('errorInterceptor', () => {
  let http: HttpClient;
  let httpTesting: HttpTestingController;
  let notification: jasmine.SpyObj<NotificationService>;
  let authService: jasmine.SpyObj<AuthService>;
  let router: jasmine.SpyObj<Router>;
  let token: string | null;

  const silencioso = { context: new HttpContext().set(SILENCIAR_TOAST_ERRO, true) };

  function configurar(role: Role | null, urlAtual = '/aluno/dashboard'): void {
    token = 'token-jwt';
    notification = jasmine.createSpyObj<NotificationService>('NotificationService', ['erro']);
    authService = jasmine.createSpyObj<AuthService>('AuthService', ['logout', 'getToken', 'role']);
    authService.getToken.and.callFake(() => token);
    authService.logout.and.callFake(() => (token = null));
    authService.role.and.returnValue(role);
    router = jasmine.createSpyObj<Router>('Router', ['navigate'], { url: urlAtual, events: EMPTY });

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([errorInterceptor])),
        provideHttpClientTesting(),
        { provide: NotificationService, useValue: notification },
        { provide: AuthService, useValue: authService },
        { provide: Router, useValue: router },
      ],
    });
    http = TestBed.inject(HttpClient);
    httpTesting = TestBed.inject(HttpTestingController);
  }

  function responder(url: string, status: number, corpo: { detail: string } | null = null): void {
    httpTesting.expectOne(url).flush(corpo, { status, statusText: String(status) });
  }

  afterEach(() => httpTesting.verify());

  describe('com aluno logado', () => {
    beforeEach(() => configurar(Role.ROLE_ALUNO));

    it('exibe toast em erros comuns', () => {
      http.get('/api/teste').subscribe({ error: () => undefined });
      responder('/api/teste', 500, { detail: 'Falhou' });

      expect(notification.erro).toHaveBeenCalledWith('Falhou');
    });

    it('não exibe toast quando a requisição pede silêncio', () => {
      http.get('/api/teste', silencioso).subscribe({ error: () => undefined });
      responder('/api/teste', 503);

      expect(notification.erro).not.toHaveBeenCalled();
    });

    it('encerra a sessão em 401 e leva ao login do aluno', () => {
      http.get('/api/aluno/certificados').subscribe({ error: () => undefined });
      responder('/api/aluno/certificados', 401, { detail: 'Autenticação necessária. Faça login novamente.' });

      expect(authService.logout).toHaveBeenCalledTimes(1);
      expect(notification.erro).toHaveBeenCalledOnceWith(MENSAGEM_SESSAO_EXPIRADA);
      expect(router.navigate).toHaveBeenCalledOnceWith(['/login']);
    });

    it('encerra a sessão em 401 do polling silencioso, só com o toast de sessão expirada', () => {
      http.get('/api/aluno/notificacoes/nao-lidas/contagem', silencioso).subscribe({ error: () => undefined });
      responder('/api/aluno/notificacoes/nao-lidas/contagem', 401);

      expect(authService.logout).toHaveBeenCalledTimes(1);
      expect(notification.erro).toHaveBeenCalledOnceWith(MENSAGEM_SESSAO_EXPIRADA);
      expect(router.navigate).toHaveBeenCalledOnceWith(['/login']);
    });

    it('trata apenas o primeiro 401 quando várias requisições falham juntas', () => {
      http.get('/api/aluno/dashboard').subscribe({ error: () => undefined });
      http.get('/api/aluno/certificados').subscribe({ error: () => undefined });
      http.get('/api/aluno/notificacoes/nao-lidas/contagem', silencioso).subscribe({ error: () => undefined });

      responder('/api/aluno/dashboard', 401);
      responder('/api/aluno/certificados', 401);
      responder('/api/aluno/notificacoes/nao-lidas/contagem', 401);

      expect(authService.logout).toHaveBeenCalledTimes(1);
      expect(notification.erro).toHaveBeenCalledOnceWith(MENSAGEM_SESSAO_EXPIRADA);
      expect(router.navigate).toHaveBeenCalledTimes(1);
    });

    it('não encerra a sessão nem exibe toast em 401 do login', () => {
      let status: number | undefined;
      http.post('/api/auth/login', {}).subscribe({ error: (erro) => (status = erro.status) });
      responder('/api/auth/login', 401, { detail: 'Credenciais inválidas.' });

      expect(status).toBe(401);
      expect(authService.logout).not.toHaveBeenCalled();
      expect(router.navigate).not.toHaveBeenCalled();
      expect(notification.erro).not.toHaveBeenCalled();
    });

    it('não exibe toast em outros erros do login', () => {
      http.post('/api/auth/login', {}).subscribe({ error: () => undefined });
      responder('/api/auth/login', 400, { detail: 'Um ou mais campos são inválidos.' });

      expect(notification.erro).not.toHaveBeenCalled();
    });

    it('exibe o detalhe em 403 sem encerrar a sessão', () => {
      http.get('/api/coordenacao/dashboard').subscribe({ error: () => undefined });
      responder('/api/coordenacao/dashboard', 403, { detail: 'Acesso negado para este recurso.' });

      expect(authService.logout).not.toHaveBeenCalled();
      expect(router.navigate).not.toHaveBeenCalled();
      expect(notification.erro).toHaveBeenCalledOnceWith('Acesso negado para este recurso.');
    });

    it('não exibe toast nem encerra a sessão em 403 silencioso', () => {
      http.get('/api/teste', silencioso).subscribe({ error: () => undefined });
      responder('/api/teste', 403, { detail: 'Acesso negado para este recurso.' });

      expect(authService.logout).not.toHaveBeenCalled();
      expect(notification.erro).not.toHaveBeenCalled();
    });
  });

  it('leva o coordenador ao login da coordenação em 401, mesmo fora das rotas da coordenação', () => {
    configurar(Role.ROLE_COORDENADOR, '/');

    http.get('/api/coordenacao/dashboard').subscribe({ error: () => undefined });
    responder('/api/coordenacao/dashboard', 401);

    expect(router.navigate).toHaveBeenCalledOnceWith(['/coordenacao/login']);
  });

  it('usa a URL atual para escolher o login quando a role não é conhecida', () => {
    configurar(null, '/coordenacao/triagem');

    http.get('/api/coordenacao/protocolos').subscribe({ error: () => undefined });
    responder('/api/coordenacao/protocolos', 401);

    expect(router.navigate).toHaveBeenCalledOnceWith(['/coordenacao/login']);
  });
});
