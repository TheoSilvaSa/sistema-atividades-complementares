import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Chart, ChartData } from 'chart.js';

import { GraficoComponent, TipoGrafico } from './grafico.component';

describe('GraficoComponent', () => {
  let fixture: ComponentFixture<GraficoComponent>;

  const dados: ChartData<TipoGrafico> = {
    labels: ['Aprovados', 'Rejeitados'],
    datasets: [{ data: [8, 2] }],
  };

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [GraficoComponent] });
    fixture = TestBed.createComponent(GraficoComponent);
    fixture.componentRef.setInput('tipo', 'doughnut');
    fixture.componentRef.setInput('dados', dados);
    fixture.componentRef.setInput('descricao', 'Situação dos certificados');
    fixture.componentRef.setInput('opcoes', { animation: false });
    fixture.detectChanges();
  });

  function canvas(): HTMLCanvasElement {
    return fixture.nativeElement.querySelector('canvas');
  }

  it('cria o gráfico no canvas com o tipo e os dados informados', () => {
    const grafico = Chart.getChart(canvas());

    expect(grafico).toBeDefined();
    expect((grafico!.config as { type: string }).type).toBe('doughnut');
    expect(grafico!.data.datasets[0].data).toEqual([8, 2]);
    expect(grafico!.options.maintainAspectRatio).toBeFalse();
  });

  it('atualiza o mesmo gráfico quando os dados mudam', () => {
    const original = Chart.getChart(canvas());

    fixture.componentRef.setInput('dados', { labels: ['Aprovados', 'Rejeitados'], datasets: [{ data: [9, 3] }] });
    fixture.detectChanges();

    expect(Chart.getChart(canvas())).toBe(original);
    expect(original!.data.datasets[0].data).toEqual([9, 3]);
  });

  it('recria o gráfico quando o tipo muda', () => {
    const original = Chart.getChart(canvas());

    fixture.componentRef.setInput('tipo', 'bar');
    fixture.detectChanges();

    const novo = Chart.getChart(canvas());
    expect(novo).not.toBe(original);
    expect((novo!.config as { type: string }).type).toBe('bar');
  });

  it('destrói o gráfico ao sair da tela', () => {
    const elemento = canvas();

    fixture.destroy();

    expect(Chart.getChart(elemento)).toBeUndefined();
  });

  it('descreve o gráfico e lista os valores para leitores de tela', () => {
    expect(canvas().getAttribute('role')).toBe('img');
    expect(canvas().getAttribute('aria-label')).toBe('Situação dos certificados');

    const itens = Array.from(fixture.nativeElement.querySelectorAll('[data-testid="grafico-valores"] li')).map((item) =>
      (item as HTMLElement).textContent?.trim(),
    );
    expect(itens).toEqual(['Aprovados: 8', 'Rejeitados: 2']);
  });
});
