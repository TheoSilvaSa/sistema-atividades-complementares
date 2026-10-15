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
      of({
        cargaHorariaComplementarExigida: 200,
        totalHorasAproveitadas: 50,
        percentualConcluido: 25,
        distribuicaoPorCategoria: [
          { categoriaNome: 'Seminários na Fatesg', horasAproveitadas: 20, tetoHoras: null },
          { categoriaNome: 'Monitoria Acadêmica', horasAproveitadas: 30, tetoHoras: 30 },
        ],
      }),
    );
    extratoService = jasmine.createSpyObj<ExtratoService>('ExtratoService', ['baixarMeuExtrato', 'baixarMeuExtratoCsv']);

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

  function botao(testId = 'baixar-meu-extrato'): HTMLButtonElement {
    return fixture.debugElement.query(By.css(`[data-testid="${testId}"]`)).nativeElement;
  }

  it('baixa o próprio extrato e bloqueia o botão até o download terminar', () => {
    const download = new Subject<void>();
    extratoService.baixarMeuExtrato.and.returnValue(download);

    botao().click();
    fixture.detectChanges();

    expect(extratoService.baixarMeuExtrato).toHaveBeenCalledTimes(1);
    expect(botao().disabled).toBeTrue();
    expect(botao().textContent?.trim()).toBe('Gerando…');

    download.complete();
    fixture.detectChanges();

    expect(botao().disabled).toBeFalse();
    expect(botao().textContent?.trim()).toBe('Extrato PDF');
  });

  it('baixa o próprio extrato em CSV e bloqueia os dois botões até o download terminar', () => {
    const download = new Subject<void>();
    extratoService.baixarMeuExtratoCsv.and.returnValue(download);

    botao('baixar-meu-extrato-csv').click();
    fixture.detectChanges();

    expect(extratoService.baixarMeuExtratoCsv).toHaveBeenCalledTimes(1);
    expect(extratoService.baixarMeuExtrato).not.toHaveBeenCalled();
    expect(botao('baixar-meu-extrato-csv').textContent?.trim()).toBe('Gerando…');
    expect(botao('baixar-meu-extrato-csv').disabled).toBeTrue();
    expect(botao().disabled).toBeTrue();
    expect(botao().textContent?.trim()).toBe('Extrato PDF');

    download.complete();
    fixture.detectChanges();

    expect(botao('baixar-meu-extrato-csv').disabled).toBeFalse();
    expect(botao('baixar-meu-extrato-csv').textContent?.trim()).toBe('Extrato CSV');
    expect(botao().disabled).toBeFalse();
  });

  it('mostra "sem limite" sem barra para categoria sem teto e mantém a barra das demais', () => {
    const [semLimite, comTeto] = fixture.debugElement
      .queryAll(By.css('[data-testid="distribuicao-categoria"]'))
      .map((item) => item.nativeElement as HTMLElement);

    expect(semLimite.textContent).toContain('20h · sem limite');
    expect(semLimite.textContent).not.toContain('null');
    expect(semLimite.querySelector('.bg-emerald-500')).toBeNull();

    expect(comTeto.textContent).toContain('30h de 30h');
    expect((comTeto.querySelector('.bg-emerald-500') as HTMLElement).style.width).toBe('100%');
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
