import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';

import { NotificacaoResponse } from '../../../core/models/dto';
import { Role } from '../../../core/models/enums';
import { AuthService } from '../../../core/services/auth.service';
import { NotificacoesAlunoService } from '../../../core/services/notificacoes-aluno.service';
import { AlunoLayoutComponent } from './aluno-layout.component';

describe('AlunoLayoutComponent', () => {
  let fixture: ComponentFixture<AlunoLayoutComponent>;

  beforeEach(() => {
    const service = jasmine.createSpyObj<NotificacoesAlunoService>(
      'NotificacoesAlunoService',
      ['atualizarContagem', 'carregarRecentes', 'marcarComoLida', 'marcarTodasComoLidas', 'limpar'],
      { naoLidas: signal(0), recentes: signal<NotificacaoResponse[]>([]) },
    );
    service.atualizarContagem.and.returnValue(of({ naoLidas: 0 }));
    service.carregarRecentes.and.returnValue(of([]));

    TestBed.configureTestingModule({
      imports: [AlunoLayoutComponent],
      providers: [
        provideRouter([]),
        { provide: NotificacoesAlunoService, useValue: service },
        {
          provide: AuthService,
          useValue: {
            usuarioAtual: signal({ email: 'ana@aluno.edu.br', role: Role.ROLE_ALUNO, expiraEm: Date.now() + 60_000 }),
            autenticado: signal(true),
            logout: jasmine.createSpy('logout'),
          },
        },
      ],
    });
    fixture = TestBed.createComponent(AlunoLayoutComponent);
    fixture.detectChanges();
  });

  function clicar(seletor: string): void {
    fixture.debugElement.query(By.css(seletor)).nativeElement.click();
    fixture.detectChanges();
  }

  function sinoAberto(): boolean {
    return fixture.debugElement.query(By.css('app-sino-notificacoes button')).nativeElement.getAttribute('aria-expanded') === 'true';
  }

  function menuUsuarioAberto(): boolean {
    return fixture.debugElement.query(By.css('[data-testid="item-ajustes"]')) !== null;
  }

  it('aponta a opção Ajustes para a tela do portal do aluno', () => {
    clicar('[data-testid="botao-menu-usuario"]');

    expect(fixture.debugElement.query(By.css('[data-testid="item-ajustes"]')).nativeElement.getAttribute('href')).toBe(
      '/aluno/ajustes',
    );
  });

  it('abrir o menu do usuário fecha o dropdown do sino', () => {
    clicar('app-sino-notificacoes button');
    expect(sinoAberto()).toBeTrue();

    clicar('[data-testid="botao-menu-usuario"]');

    expect(menuUsuarioAberto()).toBeTrue();
    expect(sinoAberto()).toBeFalse();
  });

  it('abrir o sino fecha o menu do usuário', () => {
    clicar('[data-testid="botao-menu-usuario"]');
    expect(menuUsuarioAberto()).toBeTrue();

    clicar('app-sino-notificacoes button');

    expect(sinoAberto()).toBeTrue();
    expect(menuUsuarioAberto()).toBeFalse();
  });
});
