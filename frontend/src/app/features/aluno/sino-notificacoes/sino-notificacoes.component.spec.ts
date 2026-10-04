import { WritableSignal, signal } from '@angular/core';
import { ComponentFixture, TestBed, discardPeriodicTasks, fakeAsync, tick } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { Router } from '@angular/router';
import { of } from 'rxjs';

import { NotificacaoResponse } from '../../../core/models/dto';
import { TipoNotificacao } from '../../../core/models/enums';
import { AuthService } from '../../../core/services/auth.service';
import { NotificacoesAlunoService } from '../../../core/services/notificacoes-aluno.service';
import { INTERVALO_POLLING_NOTIFICACOES_MS, SinoNotificacoesComponent } from './sino-notificacoes.component';

const NAO_LIDA: NotificacaoResponse = {
  id: 1,
  protocoloId: 10,
  tipo: TipoNotificacao.REJEITADO,
  titulo: 'Certificado rejeitado',
  mensagem: 'Justificativa: Documento ilegível',
  lida: false,
  dataCriacao: '2026-10-04T12:00:00Z',
};

describe('SinoNotificacoesComponent', () => {
  let fixture: ComponentFixture<SinoNotificacoesComponent>;
  let naoLidas: WritableSignal<number>;
  let recentes: WritableSignal<NotificacaoResponse[]>;
  let autenticado: WritableSignal<boolean>;
  let service: jasmine.SpyObj<NotificacoesAlunoService>;
  let router: jasmine.SpyObj<Router>;
  let abaOculta: boolean;

  beforeEach(() => {
    naoLidas = signal(0);
    recentes = signal<NotificacaoResponse[]>([]);
    autenticado = signal(true);
    abaOculta = false;
    spyOnProperty(document, 'hidden').and.callFake(() => abaOculta);

    service = jasmine.createSpyObj<NotificacoesAlunoService>(
      'NotificacoesAlunoService',
      ['atualizarContagem', 'carregarRecentes', 'marcarComoLida', 'marcarTodasComoLidas', 'limpar'],
      { naoLidas, recentes },
    );
    service.atualizarContagem.and.returnValue(of({ naoLidas: 0 }));
    service.carregarRecentes.and.callFake(() => {
      recentes.set([NAO_LIDA]);
      return of([NAO_LIDA]);
    });
    service.marcarComoLida.and.returnValue(of(undefined));
    service.marcarTodasComoLidas.and.returnValue(of({ atualizadas: 1 }));
    router = jasmine.createSpyObj<Router>('Router', ['navigate']);

    TestBed.configureTestingModule({
      imports: [SinoNotificacoesComponent],
      providers: [
        { provide: NotificacoesAlunoService, useValue: service },
        { provide: AuthService, useValue: { autenticado } },
        { provide: Router, useValue: router },
      ],
    });
    fixture = TestBed.createComponent(SinoNotificacoesComponent);
  });

  function badge(): HTMLElement | null {
    return fixture.debugElement.query(By.css('[data-testid="badge-nao-lidas"]'))?.nativeElement ?? null;
  }

  function clicarNoSino(): void {
    fixture.debugElement.query(By.css('button')).nativeElement.click();
    fixture.detectChanges();
  }

  it('consulta o contador ao iniciar e a cada 30 segundos', fakeAsync(() => {
    fixture.detectChanges();
    tick();
    expect(service.atualizarContagem).toHaveBeenCalledTimes(1);

    tick(INTERVALO_POLLING_NOTIFICACOES_MS);
    expect(service.atualizarContagem).toHaveBeenCalledTimes(2);

    discardPeriodicTasks();
  }));

  it('não consulta enquanto a aba está oculta e retoma ao voltar a ficar visível', fakeAsync(() => {
    abaOculta = true;
    fixture.detectChanges();
    tick(INTERVALO_POLLING_NOTIFICACOES_MS);
    expect(service.atualizarContagem).not.toHaveBeenCalled();

    abaOculta = false;
    document.dispatchEvent(new Event('visibilitychange'));
    expect(service.atualizarContagem).toHaveBeenCalledTimes(1);

    discardPeriodicTasks();
  }));

  it('não consulta quando a sessão não está autenticada', fakeAsync(() => {
    autenticado.set(false);
    fixture.detectChanges();
    tick(INTERVALO_POLLING_NOTIFICACOES_MS);

    expect(service.atualizarContagem).not.toHaveBeenCalled();
    discardPeriodicTasks();
  }));

  it('para o polling e limpa o estado ao ser destruído (logout ou saída do portal)', fakeAsync(() => {
    fixture.detectChanges();
    tick();
    fixture.destroy();

    tick(INTERVALO_POLLING_NOTIFICACOES_MS * 3);

    expect(service.atualizarContagem).toHaveBeenCalledTimes(1);
    expect(service.limpar).toHaveBeenCalled();
  }));

  it('exibe o badge com o total de não lidas e "9+" acima de nove', () => {
    fixture.detectChanges();
    expect(badge()).toBeNull();

    naoLidas.set(3);
    fixture.detectChanges();
    expect(badge()?.textContent?.trim()).toBe('3');

    naoLidas.set(12);
    fixture.detectChanges();
    expect(badge()?.textContent?.trim()).toBe('9+');
    fixture.destroy();
  });

  it('carrega as recentes ao abrir e, ao clicar, marca como lida e leva ao histórico', () => {
    fixture.detectChanges();
    clicarNoSino();

    expect(service.carregarRecentes).toHaveBeenCalled();
    const item = fixture.debugElement.query(By.css('[data-testid="item-notificacao"]'));
    expect(item.nativeElement.textContent).toContain('Certificado rejeitado');

    item.nativeElement.click();
    fixture.detectChanges();

    expect(service.marcarComoLida).toHaveBeenCalledWith(1);
    expect(router.navigate).toHaveBeenCalledWith(['/aluno/historico']);
    expect(fixture.debugElement.query(By.css('[data-testid="item-notificacao"]'))).toBeNull();
    fixture.destroy();
  });

  it('marca todas como lidas pelo dropdown', () => {
    naoLidas.set(1);
    fixture.detectChanges();
    clicarNoSino();

    fixture.debugElement.query(By.css('[data-testid="marcar-todas"]')).nativeElement.click();

    expect(service.marcarTodasComoLidas).toHaveBeenCalled();
    fixture.destroy();
  });

  it('fecha o dropdown ao clicar fora', () => {
    fixture.detectChanges();
    clicarNoSino();

    document.body.click();
    fixture.detectChanges();

    expect(fixture.debugElement.query(By.css('[data-testid="item-notificacao"]'))).toBeNull();
    fixture.destroy();
  });
});
