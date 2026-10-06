import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { Subject, of } from 'rxjs';

import { DashboardService } from '../../../core/services/dashboard.service';
import { ExtratoService } from '../../../core/services/extrato.service';
import { DashboardAlunoComponent } from './dashboard-aluno.component';

describe('DashboardAlunoComponent', () => {
  let fixture: ComponentFixture<DashboardAlunoComponent>;
  let extratoService: jasmine.SpyObj<ExtratoService>;

  beforeEach(() => {
    const dashboardService = jasmine.createSpyObj<DashboardService>('DashboardService', ['dashboardAluno']);
    dashboardService.dashboardAluno.and.returnValue(
      of({ cargaHorariaComplementarExigida: 200, totalHorasAproveitadas: 50, percentualConcluido: 25, distribuicaoPorCategoria: [] }),
    );
    extratoService = jasmine.createSpyObj<ExtratoService>('ExtratoService', ['baixarMeuExtrato']);

    TestBed.configureTestingModule({
      imports: [DashboardAlunoComponent],
      providers: [
        { provide: DashboardService, useValue: dashboardService },
        { provide: ExtratoService, useValue: extratoService },
      ],
    });
    fixture = TestBed.createComponent(DashboardAlunoComponent);
    fixture.detectChanges();
  });

  function botao(): HTMLButtonElement {
    return fixture.debugElement.query(By.css('[data-testid="baixar-meu-extrato"]')).nativeElement;
  }

  it('baixa o próprio extrato e bloqueia o botão até o download terminar', () => {
    const download = new Subject<void>();
    extratoService.baixarMeuExtrato.and.returnValue(download);

    botao().click();
    fixture.detectChanges();

    expect(extratoService.baixarMeuExtrato).toHaveBeenCalledTimes(1);
    expect(botao().disabled).toBeTrue();
    expect(botao().textContent?.trim()).toBe('Gerando extrato…');

    download.complete();
    fixture.detectChanges();

    expect(botao().disabled).toBeFalse();
    expect(botao().textContent?.trim()).toBe('Baixar meu extrato');
  });

  it('libera o botão quando o download falha', () => {
    const download = new Subject<void>();
    extratoService.baixarMeuExtrato.and.returnValue(download);

    botao().click();
    download.error(new Error('falhou'));
    fixture.detectChanges();

    expect(botao().disabled).toBeFalse();
  });
});
