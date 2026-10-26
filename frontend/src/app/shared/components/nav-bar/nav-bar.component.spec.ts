import { Component, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { Router, provideRouter } from '@angular/router';

import { Role } from '../../../core/models/enums';
import { AuthService } from '../../../core/services/auth.service';
import { NavBarComponent } from './nav-bar.component';

@Component({ standalone: true, template: '' })
class TelaVaziaComponent {}

describe('NavBarComponent', () => {
  let fixture: ComponentFixture<NavBarComponent>;
  let authService: { usuarioAtual: ReturnType<typeof signal>; logout: jasmine.Spy };
  let router: Router;

  beforeEach(() => {
    authService = {
      usuarioAtual: signal({ email: 'ana@aluno.edu.br', role: Role.ROLE_ALUNO, expiraEm: Date.now() + 60_000 }),
      logout: jasmine.createSpy('logout'),
    };

    TestBed.configureTestingModule({
      imports: [NavBarComponent],
      providers: [
        provideRouter([
          { path: 'aluno/ajustes', component: TelaVaziaComponent },
          { path: 'login', component: TelaVaziaComponent },
        ]),
        { provide: AuthService, useValue: authService },
      ],
    });
    router = TestBed.inject(Router);
    fixture = TestBed.createComponent(NavBarComponent);
    fixture.componentInstance.loginPath = '/login';
    fixture.componentInstance.ajustesPath = '/aluno/ajustes';
    fixture.detectChanges();
  });

  function botaoMenu(): HTMLButtonElement {
    return fixture.debugElement.query(By.css('[data-testid="botao-menu-usuario"]')).nativeElement;
  }

  function itemAjustes(): HTMLAnchorElement | null {
    return fixture.debugElement.query(By.css('[data-testid="item-ajustes"]'))?.nativeElement ?? null;
  }

  function abrirMenu(): void {
    botaoMenu().click();
    fixture.detectChanges();
  }

  it('mostra o e-mail do usuário no botão do menu, fechado e com atributos de acessibilidade', () => {
    expect(botaoMenu().textContent).toContain('ana@aluno.edu.br');
    expect(botaoMenu().getAttribute('aria-haspopup')).toBe('menu');
    expect(botaoMenu().getAttribute('aria-expanded')).toBe('false');
    expect(itemAjustes()).toBeNull();
  });

  it('abre e fecha o menu pelo botão', () => {
    abrirMenu();
    expect(itemAjustes()).not.toBeNull();
    expect(botaoMenu().getAttribute('aria-expanded')).toBe('true');

    abrirMenu();
    expect(itemAjustes()).toBeNull();
  });

  it('fecha o menu com Esc e devolve o foco ao botão', () => {
    abrirMenu();

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    fixture.detectChanges();

    expect(itemAjustes()).toBeNull();
    expect(document.activeElement).toBe(botaoMenu());
  });

  it('fecha o menu ao clicar fora', () => {
    abrirMenu();

    document.body.click();
    fixture.detectChanges();

    expect(itemAjustes()).toBeNull();
  });

  it('navega para Ajustes e fecha o menu ao clicar na opção', async () => {
    abrirMenu();

    itemAjustes()!.click();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(router.url).toBe('/aluno/ajustes');
    expect(itemAjustes()).toBeNull();
  });

  it('mantém o botão Sair fora do menu', () => {
    const sair = fixture.debugElement
      .queryAll(By.css('button'))
      .find((botao) => botao.nativeElement.textContent.trim() === 'Sair');

    expect(sair).toBeDefined();
    sair!.nativeElement.click();
    expect(authService.logout).toHaveBeenCalled();
  });
});
