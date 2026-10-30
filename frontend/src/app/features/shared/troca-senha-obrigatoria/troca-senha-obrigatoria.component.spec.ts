import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { Router, provideRouter } from '@angular/router';

import { API_BASE_URL } from '../../../core/config/api.config';
import { TokenResponse } from '../../../core/models/dto';
import { Role } from '../../../core/models/enums';
import { AuthService } from '../../../core/services/auth.service';
import { TrocaSenhaObrigatoriaComponent } from './troca-senha-obrigatoria.component';

function token(role: Role): string {
  const exp = Math.floor((Date.now() + 3_600_000) / 1000);
  const payload = btoa(JSON.stringify({ sub: 'usuario@teste.com', role, iat: 0, exp }))
    .replace(/=+$/, '')
    .replace(/\+/g, '-')
    .replace(/\//g, '_');
  return `cabecalho.${payload}.assinatura`;
}

/** Mesmo conteúdo, outra assinatura: o token que o back-end devolve depois da troca. */
function tokenNovo(role: Role): string {
  return `${token(role)}-nova`;
}

function respostaDaTroca(role: Role): TokenResponse {
  return { accessToken: tokenNovo(role), tokenType: 'Bearer', expiresInMs: 3_600_000, trocaSenhaObrigatoria: false };
}

describe('TrocaSenhaObrigatoriaComponent', () => {
  let fixture: ComponentFixture<TrocaSenhaObrigatoriaComponent>;
  let httpTesting: HttpTestingController;
  let authService: AuthService;
  let router: Router;

  async function iniciar(role: Role): Promise<void> {
    localStorage.setItem('tcc_auth_token', token(role));
    localStorage.setItem('tcc_troca_senha', 'true');
    TestBed.configureTestingModule({
      imports: [TrocaSenhaObrigatoriaComponent],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    httpTesting = TestBed.inject(HttpTestingController);
    authService = TestBed.inject(AuthService);
    router = TestBed.inject(Router);
    spyOn(router, 'navigate').and.resolveTo(true);
    fixture = TestBed.createComponent(TrocaSenhaObrigatoriaComponent);
    fixture.detectChanges();
    await fixture.whenStable();
  }

  function preencherEEnviar(): void {
    for (const [id, valor] of [
      ['senhaAtual', 'Provisoria23'],
      ['novaSenha', 'minhaSenha9'],
      ['confirmacao', 'minhaSenha9'],
    ]) {
      const campo: HTMLInputElement = fixture.debugElement.query(By.css(`#${id}`)).nativeElement;
      campo.value = valor;
      campo.dispatchEvent(new Event('input'));
    }
    fixture.detectChanges();
    fixture.debugElement.query(By.css('form')).triggerEventHandler('ngSubmit');
  }

  afterEach(() => {
    httpTesting.verify();
    localStorage.removeItem('tcc_auth_token');
    localStorage.removeItem('tcc_troca_senha');
  });

  it('mostra o formulário no modo obrigatório, sem menus nem sino e sem chamar a API ao abrir', async () => {
    await iniciar(Role.ROLE_ALUNO);
    const texto: string = fixture.nativeElement.textContent;

    expect(fixture.debugElement.query(By.css('[data-testid="aviso-troca-obrigatoria"]'))).not.toBeNull();
    expect(texto).toContain('Troque sua senha provisória');
    expect(texto).toContain('Senha atual (provisória)');
    expect(fixture.debugElement.query(By.css('app-sino-notificacoes'))).toBeNull();
    expect(fixture.debugElement.query(By.css('app-nav-bar'))).toBeNull();
    httpTesting.expectNone(() => true);
  });

  it('ao trocar, faz só o PUT da senha, desliga a flag e leva ao início do aluno', async () => {
    await iniciar(Role.ROLE_ALUNO);

    preencherEEnviar();
    const requisicao = httpTesting.expectOne(`${API_BASE_URL}/usuarios/me/senha`);
    expect(requisicao.request.method).toBe('PUT');
    requisicao.flush(respostaDaTroca(Role.ROLE_ALUNO));
    await fixture.whenStable();

    expect(authService.trocaSenhaObrigatoria()).toBeFalse();
    expect(localStorage.getItem('tcc_troca_senha')).toBeNull();
    expect(authService.getToken()).toBe(tokenNovo(Role.ROLE_ALUNO));
    expect(router.navigate).toHaveBeenCalledOnceWith(['/aluno/dashboard']);
  });

  it('ao trocar, leva o coordenador ao início da coordenação', async () => {
    await iniciar(Role.ROLE_COORDENADOR);

    preencherEEnviar();
    httpTesting.expectOne(`${API_BASE_URL}/usuarios/me/senha`).flush(respostaDaTroca(Role.ROLE_COORDENADOR));
    await fixture.whenStable();

    expect(router.navigate).toHaveBeenCalledOnceWith(['/coordenacao/dashboard']);
  });

  it('com a senha provisória errada, mostra o erro e continua na tela', async () => {
    await iniciar(Role.ROLE_ALUNO);

    preencherEEnviar();
    httpTesting
      .expectOne(`${API_BASE_URL}/usuarios/me/senha`)
      .flush({ status: 422, detail: 'Senha atual incorreta.' }, { status: 422, statusText: 'Unprocessable Entity' });
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Senha atual incorreta.');
    expect(authService.trocaSenhaObrigatoria()).toBeTrue();
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('Sair encerra a sessão e leva ao login do perfil', async () => {
    await iniciar(Role.ROLE_COORDENADOR);

    fixture.debugElement.query(By.css('[data-testid="sair"]')).nativeElement.click();

    expect(authService.getToken()).toBeNull();
    expect(authService.trocaSenhaObrigatoria()).toBeFalse();
    expect(router.navigate).toHaveBeenCalledOnceWith(['/coordenacao/login']);
  });
});
