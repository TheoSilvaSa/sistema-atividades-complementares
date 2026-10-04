import { HttpClient, HttpContext, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';

import { AuthService } from '../services/auth.service';
import { NotificationService } from '../services/notification.service';
import { SILENCIAR_TOAST_ERRO, errorInterceptor } from './error.interceptor';

describe('errorInterceptor', () => {
  let http: HttpClient;
  let httpTesting: HttpTestingController;
  let notification: jasmine.SpyObj<NotificationService>;
  let authService: jasmine.SpyObj<AuthService>;
  let router: jasmine.SpyObj<Router>;

  const silencioso = { context: new HttpContext().set(SILENCIAR_TOAST_ERRO, true) };

  beforeEach(() => {
    notification = jasmine.createSpyObj<NotificationService>('NotificationService', ['erro']);
    authService = jasmine.createSpyObj<AuthService>('AuthService', ['logout']);
    router = jasmine.createSpyObj<Router>('Router', ['navigate'], { url: '/aluno/dashboard' });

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
  });

  afterEach(() => httpTesting.verify());

  it('exibe toast em erros comuns', () => {
    http.get('/api/teste').subscribe({ error: () => undefined });
    httpTesting.expectOne('/api/teste').flush({ detail: 'Falhou' }, { status: 500, statusText: 'Erro' });

    expect(notification.erro).toHaveBeenCalledWith('Falhou');
  });

  it('não exibe toast quando a requisição pede silêncio', () => {
    http.get('/api/teste', silencioso).subscribe({ error: () => undefined });
    httpTesting.expectOne('/api/teste').flush(null, { status: 503, statusText: 'Indisponível' });

    expect(notification.erro).not.toHaveBeenCalled();
  });

  it('continua encerrando a sessão em 401 mesmo em requisição silenciosa', () => {
    http.get('/api/teste', silencioso).subscribe({ error: () => undefined });
    httpTesting.expectOne('/api/teste').flush(null, { status: 401, statusText: 'Unauthorized' });

    expect(authService.logout).toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledWith(['/login']);
  });
});
