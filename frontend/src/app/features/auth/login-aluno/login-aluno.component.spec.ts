import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { Router, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';

import { TokenResponse } from '../../../core/models/dto';
import { CODIGO_CONTA_INATIVA } from '../../../core/models/problem-detail';
import { AuthService } from '../../../core/services/auth.service';
import { NotificationService } from '../../../core/services/notification.service';
import { MENSAGEM_CONTA_INATIVA, MENSAGEM_SESSAO_INVALIDADA, SessaoService } from '../../../core/services/sessao.service';
import { LoginAlunoComponent } from './login-aluno.component';

describe('LoginAlunoComponent', () => {
  let fixture: ComponentFixture<LoginAlunoComponent>;
  let authService: jasmine.SpyObj<AuthService>;
  let notification: jasmine.SpyObj<NotificationService>;
  let sessaoService: jasmine.SpyObj<SessaoService>;
  let router: Router;

  beforeEach(async () => {
    authService = jasmine.createSpyObj<AuthService>('AuthService', ['loginAluno']);
    notification = jasmine.createSpyObj<NotificationService>('NotificationService', ['sucesso', 'erro']);
    sessaoService = jasmine.createSpyObj<SessaoService>('SessaoService', ['consumirAvisoLogin']);
    sessaoService.consumirAvisoLogin.and.returnValue(null);
    TestBed.configureTestingModule({
      imports: [LoginAlunoComponent],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: authService },
        { provide: NotificationService, useValue: notification },
        { provide: SessaoService, useValue: sessaoService },
      ],
    });
    router = TestBed.inject(Router);
    spyOn(router, 'navigate').and.resolveTo(true);
    fixture = TestBed.createComponent(LoginAlunoComponent);
    fixture.detectChanges();
    await fixture.whenStable();
  });

  function entrar(trocaSenhaObrigatoria: boolean): void {
    const resposta: TokenResponse = { accessToken: 'token', tokenType: 'Bearer', expiresInMs: 3_600_000, trocaSenhaObrigatoria };
    authService.loginAluno.and.returnValue(of(resposta));
    for (const [id, valor] of [
      ['email', 'usuario@teste.com'],
      ['senha', 'senha123'],
    ]) {
      const campo: HTMLInputElement = fixture.debugElement.query(By.css(`#${id}`)).nativeElement;
      campo.value = valor;
      campo.dispatchEvent(new Event('input'));
    }
    fixture.debugElement.query(By.css('form')).triggerEventHandler('ngSubmit');
  }

  it('sem troca obrigatória, mostra o toast de sucesso e segue para o início', () => {
    entrar(false);

    expect(authService.loginAluno).toHaveBeenCalledOnceWith({ email: 'usuario@teste.com', senha: 'senha123' });
    expect(notification.sucesso).toHaveBeenCalledOnceWith('Login realizado com sucesso!');
    expect(router.navigate).toHaveBeenCalledOnceWith(['/aluno/dashboard']);
  });

  it('com troca obrigatória, não mostra o toast de sucesso e segue para o guard levar à troca', () => {
    entrar(true);

    expect(notification.sucesso).not.toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledOnceWith(['/aluno/dashboard']);
  });

  it('sem sessão encerrada por código, não mostra aviso', () => {
    expect(fixture.debugElement.query(By.css('[data-testid="aviso-sessao"]'))).toBeNull();
  });

  it('mostra o aviso da sessão encerrada pela troca de senha, sem toast, e o tira ao tentar entrar', async () => {
    sessaoService.consumirAvisoLogin.and.returnValue(MENSAGEM_SESSAO_INVALIDADA);
    fixture = TestBed.createComponent(LoginAlunoComponent);
    fixture.detectChanges();
    await fixture.whenStable();

    const aviso = fixture.debugElement.query(By.css('[data-testid="aviso-sessao"]'));
    expect(aviso.nativeElement.textContent).toContain(MENSAGEM_SESSAO_INVALIDADA);
    expect(notification.erro).not.toHaveBeenCalled();

    entrar(false);
    fixture.detectChanges();
    expect(fixture.debugElement.query(By.css('[data-testid="aviso-sessao"]'))).toBeNull();
  });

  it('login de conta inativa (senha correta) mostra uma única mensagem no formulário, sem toast', () => {
    authService.loginAluno.and.returnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 401,
            error: { status: 401, detail: MENSAGEM_CONTA_INATIVA, codigo: CODIGO_CONTA_INATIVA },
          }),
      ),
    );
    for (const [id, valor] of [
      ['email', 'usuario@teste.com'],
      ['senha', 'senha123'],
    ]) {
      const campo: HTMLInputElement = fixture.debugElement.query(By.css(`#${id}`)).nativeElement;
      campo.value = valor;
      campo.dispatchEvent(new Event('input'));
    }
    fixture.debugElement.query(By.css('form')).triggerEventHandler('ngSubmit');
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain(MENSAGEM_CONTA_INATIVA);
    expect(fixture.nativeElement.textContent).not.toContain('E-mail ou senha inválidos.');
    expect(fixture.debugElement.query(By.css('[data-testid="aviso-sessao"]'))).toBeNull();
    expect(notification.erro).not.toHaveBeenCalled();
  });

  it('mostra o aviso de conta desativada quando a sessão aberta foi encerrada por isso', async () => {
    sessaoService.consumirAvisoLogin.and.returnValue(MENSAGEM_CONTA_INATIVA);
    fixture = TestBed.createComponent(LoginAlunoComponent);
    fixture.detectChanges();
    await fixture.whenStable();

    expect(fixture.debugElement.query(By.css('[data-testid="aviso-sessao"]')).nativeElement.textContent).toContain(
      MENSAGEM_CONTA_INATIVA,
    );
  });
});
