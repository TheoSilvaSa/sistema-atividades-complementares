import { HttpClient, HttpContext, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { EMPTY } from 'rxjs';

import { Role } from '../models/enums';
import { CODIGO_CONTA_INATIVA, CODIGO_SESSAO_EXPIRADA, CODIGO_TROCA_SENHA_OBRIGATORIA } from '../models/problem-detail';
import { AuthService } from '../services/auth.service';
import { NotificationService } from '../services/notification.service';
import {
  MENSAGEM_CONTA_INATIVA,
  MENSAGEM_SESSAO_EXPIRADA,
  MENSAGEM_SESSAO_INVALIDADA,
  SessaoService,
} from '../services/sessao.service';
import { CODIGOS_TRATADOS_PELA_TELA, SILENCIAR_TOAST_ERRO, errorInterceptor } from './error.interceptor';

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
    authService = jasmine.createSpyObj<AuthService>('AuthService', ['logout', 'getToken', 'role', 'exigirTrocaSenha']);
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

  describe('com códigos tratados pela tela', () => {
    const tratadosPelaTela = { context: new HttpContext().set(CODIGOS_TRATADOS_PELA_TELA, ['DECISAO_CONCORRENTE']) };

    beforeEach(() => configurar(Role.ROLE_COORDENADOR));

    it('não exibe toast para o código listado e repassa o erro à tela', () => {
      let status: number | undefined;
      http.post('/api/teste', {}, tratadosPelaTela).subscribe({ error: (erro) => (status = erro.status) });
      httpTesting.expectOne('/api/teste').flush({ detail: 'Conflito', codigo: 'DECISAO_CONCORRENTE' }, { status: 409, statusText: '409' });

      expect(status).toBe(409);
      expect(notification.erro).not.toHaveBeenCalled();
    });

    it('mantém o toast em erro sem código ou com outro código', () => {
      http.post('/api/sem-codigo', {}, tratadosPelaTela).subscribe({ error: () => undefined });
      http.post('/api/outro-codigo', {}, tratadosPelaTela).subscribe({ error: () => undefined });
      responder('/api/sem-codigo', 500, { detail: 'Falhou' });
      httpTesting.expectOne('/api/outro-codigo').flush({ detail: 'Outro', codigo: 'OUTRO' }, { status: 422, statusText: '422' });

      expect(notification.erro.calls.allArgs()).toEqual([['Falhou'], ['Outro']]);
    });

    it('continua encerrando a sessão em 401', () => {
      http.post('/api/teste', {}, tratadosPelaTela).subscribe({ error: () => undefined });
      responder('/api/teste', 401);

      expect(authService.logout).toHaveBeenCalledTimes(1);
    });
  });

  describe('com a troca de senha obrigatória pendente', () => {
    const trocaObrigatoria = {
      status: 403,
      detail: 'Troque a senha provisória para continuar.',
      codigo: CODIGO_TROCA_SENHA_OBRIGATORIA,
    };

    it('leva à tela de troca sem toast e sem encerrar a sessão', () => {
      configurar(Role.ROLE_ALUNO);
      let status: number | undefined;

      http.get('/api/aluno/dashboard').subscribe({ error: (erro) => (status = erro.status) });
      httpTesting.expectOne('/api/aluno/dashboard').flush(trocaObrigatoria, { status: 403, statusText: '403' });

      expect(status).toBe(403);
      expect(authService.exigirTrocaSenha).toHaveBeenCalledTimes(1);
      expect(router.navigate).toHaveBeenCalledOnceWith(['/trocar-senha']);
      expect(authService.logout).not.toHaveBeenCalled();
      expect(notification.erro).not.toHaveBeenCalled();
    });

    it('trata o 403 do polling silencioso do mesmo jeito', () => {
      configurar(Role.ROLE_ALUNO);

      http.get('/api/aluno/notificacoes/nao-lidas/contagem', silencioso).subscribe({ error: () => undefined });
      httpTesting
        .expectOne('/api/aluno/notificacoes/nao-lidas/contagem')
        .flush(trocaObrigatoria, { status: 403, statusText: '403' });

      expect(router.navigate).toHaveBeenCalledOnceWith(['/trocar-senha']);
      expect(notification.erro).not.toHaveBeenCalled();
    });

    it('não navega de novo quando já está na tela de troca', () => {
      configurar(Role.ROLE_COORDENADOR, '/trocar-senha');

      http.get('/api/coordenacao/dashboard').subscribe({ error: () => undefined });
      httpTesting.expectOne('/api/coordenacao/dashboard').flush(trocaObrigatoria, { status: 403, statusText: '403' });

      expect(authService.exigirTrocaSenha).toHaveBeenCalledTimes(1);
      expect(router.navigate).not.toHaveBeenCalled();
    });

    it('lê o código também no corpo Blob dos downloads', async () => {
      configurar(Role.ROLE_COORDENADOR, '/coordenacao/alunos');
      const corpo = new Blob([JSON.stringify(trocaObrigatoria)], { type: 'application/problem+json' });
      const erro = new Promise<number>((resolve) =>
        http
          .get('/api/coordenacao/alunos/1/extrato', { ...silencioso, responseType: 'blob' })
          .subscribe({ error: (e) => resolve(e.status) }),
      );

      httpTesting.expectOne('/api/coordenacao/alunos/1/extrato').flush(corpo, { status: 403, statusText: '403' });

      expect(await erro).toBe(403);
      expect(router.navigate).toHaveBeenCalledOnceWith(['/trocar-senha']);
      expect(notification.erro).not.toHaveBeenCalled();
    });

    it('mantém o toast no 403 em Blob sem o código', async () => {
      configurar(Role.ROLE_ALUNO);
      const corpo = new Blob([JSON.stringify({ status: 403, detail: 'Acesso negado para este recurso.' })]);
      const erro = new Promise<void>((resolve) =>
        http.get('/api/teste', { responseType: 'blob' }).subscribe({ error: () => resolve() }),
      );

      httpTesting.expectOne('/api/teste').flush(corpo, { status: 403, statusText: '403' });
      await erro;

      expect(authService.exigirTrocaSenha).not.toHaveBeenCalled();
      expect(notification.erro).toHaveBeenCalledOnceWith('Acesso negado para este recurso.');
    });
  });

  describe('com a sessão invalidada por troca de senha', () => {
    const sessaoExpirada = {
      status: 401,
      detail: 'Sua sessão foi encerrada porque a senha foi alterada. Faça login novamente.',
      codigo: CODIGO_SESSAO_EXPIRADA,
    };
    const contaInativa = {
      status: 401,
      detail: 'Sua conta foi desativada. Procure a coordenação.',
      codigo: CODIGO_CONTA_INATIVA,
    };

    it('encerra a sessão sem toast e deixa o aviso para a tela de login', () => {
      configurar(Role.ROLE_ALUNO);

      http.get('/api/aluno/dashboard').subscribe({ error: () => undefined });
      responder('/api/aluno/dashboard', 401, sessaoExpirada);

      expect(authService.logout).toHaveBeenCalledTimes(1);
      expect(notification.erro).not.toHaveBeenCalled();
      expect(router.navigate).toHaveBeenCalledOnceWith(['/login']);
      expect(TestBed.inject(SessaoService).consumirAvisoLogin()).toBe(MENSAGEM_SESSAO_INVALIDADA);
    });

    it('trata o 401 do polling silencioso do mesmo jeito, uma única vez', () => {
      configurar(Role.ROLE_ALUNO);

      http.get('/api/aluno/notificacoes/nao-lidas/contagem', silencioso).subscribe({ error: () => undefined });
      http.get('/api/aluno/certificados').subscribe({ error: () => undefined });
      responder('/api/aluno/notificacoes/nao-lidas/contagem', 401, sessaoExpirada);
      responder('/api/aluno/certificados', 401, sessaoExpirada);

      expect(authService.logout).toHaveBeenCalledTimes(1);
      expect(notification.erro).not.toHaveBeenCalled();
      expect(router.navigate).toHaveBeenCalledTimes(1);
    });

    it('lê o código também no corpo Blob dos downloads', async () => {
      configurar(Role.ROLE_COORDENADOR, '/coordenacao/alunos');
      const corpo = new Blob([JSON.stringify(sessaoExpirada)], { type: 'application/problem+json' });
      const erro = new Promise<number>((resolve) =>
        http
          .get('/api/coordenacao/alunos/1/extrato', { ...silencioso, responseType: 'blob' })
          .subscribe({ error: (e) => resolve(e.status) }),
      );

      httpTesting.expectOne('/api/coordenacao/alunos/1/extrato').flush(corpo, { status: 401, statusText: '401' });

      expect(await erro).toBe(401);
      expect(router.navigate).toHaveBeenCalledOnceWith(['/coordenacao/login']);
      expect(notification.erro).not.toHaveBeenCalled();
      expect(TestBed.inject(SessaoService).consumirAvisoLogin()).toBe(MENSAGEM_SESSAO_INVALIDADA);
    });

    it('com CONTA_INATIVA, encerra a sessão sem toast e deixa o aviso de conta desativada', () => {
      configurar(Role.ROLE_ALUNO);

      http.get('/api/aluno/notificacoes/nao-lidas/contagem', silencioso).subscribe({ error: () => undefined });
      responder('/api/aluno/notificacoes/nao-lidas/contagem', 401, contaInativa);

      expect(authService.logout).toHaveBeenCalledTimes(1);
      expect(notification.erro).not.toHaveBeenCalled();
      expect(TestBed.inject(SessaoService).consumirAvisoLogin()).toBe(MENSAGEM_CONTA_INATIVA);
    });

    it('mantém o toast de sessão expirada no 401 em Blob sem código', async () => {
      configurar(Role.ROLE_ALUNO);
      const erro = new Promise<void>((resolve) =>
        http.get('/api/aluno/extrato', { responseType: 'blob' }).subscribe({ error: () => resolve() }),
      );

      httpTesting.expectOne('/api/aluno/extrato').flush(new Blob(['']), { status: 401, statusText: '401' });
      await erro;

      expect(notification.erro).toHaveBeenCalledOnceWith(MENSAGEM_SESSAO_EXPIRADA);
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
