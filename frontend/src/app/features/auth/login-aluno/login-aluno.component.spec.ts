import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { Router, provideRouter } from '@angular/router';
import { of } from 'rxjs';

import { TokenResponse } from '../../../core/models/dto';
import { AuthService } from '../../../core/services/auth.service';
import { NotificationService } from '../../../core/services/notification.service';
import { LoginAlunoComponent } from './login-aluno.component';

describe('LoginAlunoComponent', () => {
  let fixture: ComponentFixture<LoginAlunoComponent>;
  let authService: jasmine.SpyObj<AuthService>;
  let notification: jasmine.SpyObj<NotificationService>;
  let router: Router;

  beforeEach(async () => {
    authService = jasmine.createSpyObj<AuthService>('AuthService', ['loginAluno']);
    notification = jasmine.createSpyObj<NotificationService>('NotificationService', ['sucesso', 'erro']);
    TestBed.configureTestingModule({
      imports: [LoginAlunoComponent],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: authService },
        { provide: NotificationService, useValue: notification },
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
});
