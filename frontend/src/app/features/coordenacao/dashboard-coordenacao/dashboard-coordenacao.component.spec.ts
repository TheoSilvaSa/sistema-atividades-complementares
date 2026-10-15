import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { Subject, of, throwError } from 'rxjs';

import { DashboardCoordenadorResponse } from '../../../core/models/dto';
import { FaixaProgresso, MotivoRevisao } from '../../../core/models/enums';
import { DashboardService } from '../../../core/services/dashboard.service';
import { GraficoComponent } from '../../../shared/components/grafico/grafico.component';
import { DashboardCoordenacaoComponent } from './dashboard-coordenacao.component';

function painel(parcial: Partial<DashboardCoordenadorResponse> = {}): DashboardCoordenadorResponse {
  return {
    totalPendentes: 4,
    totalEmAnalise: 3,
    totalAprovados: 10,
    totalRejeitados: 3,
    totalAlunosAptos: 2,
    totalAlunosPendentes: 9,
    alunosPorFaixa: [
      { faixa: FaixaProgresso.DE_0_A_25, quantidade: 3 },
      { faixa: FaixaProgresso.DE_25_A_50, quantidade: 2 },
      { faixa: FaixaProgresso.DE_50_A_75, quantidade: 1 },
      { faixa: FaixaProgresso.DE_75_A_100, quantidade: 1 },
      { faixa: FaixaProgresso.CONCLUIDO, quantidade: 2 },
      { faixa: FaixaProgresso.SEM_CARGA_DEFINIDA, quantidade: 2 },
    ],
    categoriasMaisUsadas: [
      { categoriaId: 1, nome: 'Monitoria Acadêmica', ativa: true, horasAprovadas: 120 },
      { categoriaId: 2, nome: 'Categoria antiga', ativa: false, horasAprovadas: 30 },
    ],
    enviosPorMes: Array.from({ length: 12 }, (_, i) => ({
      ano: i < 2 ? 2025 : 2026,
      mes: ((i + 10) % 12) + 1,
      quantidade: i === 11 ? 7 : 1,
    })),
    totalDiretoAuditoria: 15,
    revisoesPorMotivo: [
      { motivo: MotivoRevisao.BAIXA_CONFIANCA_OCR, quantidade: 2 },
      { motivo: MotivoRevisao.CARGA_HORARIA_NAO_IDENTIFICADA, quantidade: 0 },
      { motivo: MotivoRevisao.DIVERGENCIA_DADOS_ALUNO, quantidade: 3 },
      { motivo: MotivoRevisao.TEXTRACT_INDISPONIVEL, quantidade: 0 },
    ],
    ...parcial,
  };
}

function painelVazio(): DashboardCoordenadorResponse {
  return painel({
    totalPendentes: 0,
    totalEmAnalise: 0,
    totalAprovados: 0,
    totalRejeitados: 0,
    totalAlunosAptos: 0,
    totalAlunosPendentes: 0,
    alunosPorFaixa: Object.values(FaixaProgresso).map((faixa) => ({ faixa, quantidade: 0 })),
    categoriasMaisUsadas: [],
    enviosPorMes: Array.from({ length: 12 }, (_, i) => ({ ano: 2026, mes: i + 1, quantidade: 0 })),
    totalDiretoAuditoria: 0,
    revisoesPorMotivo: Object.values(MotivoRevisao).map((motivo) => ({ motivo, quantidade: 0 })),
  });
}

describe('DashboardCoordenacaoComponent', () => {
  let fixture: ComponentFixture<DashboardCoordenacaoComponent>;
  let dashboardService: jasmine.SpyObj<DashboardService>;

  beforeEach(() => {
    dashboardService = jasmine.createSpyObj<DashboardService>('DashboardService', ['dashboardCoordenador']);
    TestBed.configureTestingModule({
      imports: [DashboardCoordenacaoComponent],
      providers: [{ provide: DashboardService, useValue: dashboardService }],
    });
  });

  function criar(resposta = of(painel())): void {
    dashboardService.dashboardCoordenador.and.returnValue(resposta);
    fixture = TestBed.createComponent(DashboardCoordenacaoComponent);
    fixture.detectChanges();
  }

  function painelPorId(testId: string): HTMLElement {
    return fixture.debugElement.query(By.css(`[data-testid="${testId}"]`)).nativeElement;
  }

  function grafico(testId: string): GraficoComponent | null {
    const elemento = fixture.debugElement.query(By.css(`[data-testid="${testId}"] app-grafico`));
    return elemento ? (elemento.componentInstance as GraficoComponent) : null;
  }

  function texto(elemento: HTMLElement): string {
    return (elemento.textContent ?? '').replace(/\s+/g, ' ').trim();
  }

  it('mantém os cartões de totais e a situação dos discentes', () => {
    criar();

    const cartoes = fixture.debugElement
      .queryAll(By.css('.grid-cols-2 > div'))
      .map((item) => Array.from((item.nativeElement as HTMLElement).querySelectorAll('p')).map(texto).join(' '));
    expect(cartoes).toEqual(['Aguardando Auditoria 4', 'Revisão Necessária 3', 'Aprovados 10', 'Rejeitados 3']);
    expect(texto(fixture.nativeElement)).toContain('2 / 11');
  });

  it('mostra a rosca com aguardando auditoria, revisão necessária, aprovados e rejeitados', () => {
    criar();

    const rosca = grafico('painel-situacao')!;
    expect(rosca.tipo).toBe('doughnut');
    expect(rosca.dados.labels).toEqual(['Aguardando Auditoria', 'Revisão Necessária', 'Aprovado', 'Rejeitado']);
    expect(rosca.dados.datasets[0].data).toEqual([4, 3, 10, 3]);
  });

  it('mostra as faixas de progresso e informa à parte os alunos sem carga definida', () => {
    criar();

    const colunas = grafico('painel-faixas')!;
    expect(colunas.dados.labels).toEqual(['0–25%', '25–50%', '50–75%', '75–99%', 'Concluído']);
    expect(colunas.dados.datasets[0].data).toEqual([3, 2, 1, 1, 2]);
    expect(texto(painelPorId('alunos-sem-carga'))).toContain('2 alunos sem curso ou sem carga exigida definida');
  });

  it('mostra as categorias mais usadas marcando as inativas', () => {
    criar();

    const barras = grafico('painel-categorias')!;
    expect(barras.dados.labels).toEqual(['Monitoria Acadêmica', 'Categoria antiga (inativa)']);
    expect(barras.dados.datasets[0].data).toEqual([120, 30]);
    expect(barras.opcoes.indexAxis).toBe('y');
  });

  it('quebra os nomes longos das categorias em linhas e mostra o nome completo no tooltip', () => {
    const nomeLongo = 'Participação em Projeto de Pesquisa / Iniciação Científica';
    criar(of(painel({ categoriasMaisUsadas: [{ categoriaId: 1, nome: nomeLongo, ativa: true, horasAprovadas: 30 }] })));

    const opcoes = grafico('painel-categorias')!.opcoes as any;
    const rotulo = opcoes.scales.y.ticks.callback.call({ getLabelForValue: () => nomeLongo }, 0, 0, []);
    expect(rotulo).toEqual(['Participação em Projeto de', 'Pesquisa / Iniciação…']);
    expect(opcoes.plugins.tooltip.callbacks.title([{ label: nomeLongo }])).toBe(nomeLongo);
  });

  it('mostra os envios dos últimos 12 meses com mês e ano abreviados', () => {
    criar();

    const colunas = grafico('painel-envios')!;
    expect(colunas.dados.labels?.length).toBe(12);
    expect(colunas.dados.labels?.[0]).toBe('nov/25');
    expect(colunas.dados.labels?.[11]).toBe('out/26');
    expect(colunas.dados.datasets[0].data[11]).toBe(7);
  });

  it('mostra o percentual que foi direto para auditoria e as revisões por motivo', () => {
    criar();

    expect(texto(painelPorId('percentual-direto'))).toContain('75%');
    expect(texto(painelPorId('percentual-direto'))).toContain('15 de 20 certificados sem revisão');
    const barras = grafico('painel-ia')!;
    expect(barras.dados.labels).toEqual([
      'Baixa confiança do OCR',
      'Carga horária não identificada',
      'Divergência nos dados do aluno',
      'Serviço de OCR indisponível',
    ]);
    expect(barras.dados.datasets[0].data).toEqual([2, 0, 3, 0]);
  });

  it('avisa quando nenhum certificado precisou de revisão', () => {
    criar(of(painel({ revisoesPorMotivo: Object.values(MotivoRevisao).map((motivo) => ({ motivo, quantidade: 0 })) })));

    expect(texto(painelPorId('percentual-direto'))).toContain('100%');
    expect(texto(painelPorId('sem-revisoes'))).toBe('Nenhum certificado precisou de revisão.');
    expect(grafico('painel-ia')).toBeNull();
  });

  it('painel sem dados mostra o estado vazio em todos os gráficos', () => {
    criar(of(painelVazio()));

    expect(fixture.debugElement.queryAll(By.css('app-grafico')).length).toBe(0);
    const vazios = fixture.debugElement
      .queryAll(By.css('[data-testid="cartao-vazio"]'))
      .map((item) => texto(item.nativeElement));
    expect(vazios).toEqual([
      'Nenhum certificado enviado ainda.',
      'Nenhum aluno com carga horária definida.',
      'Nenhuma hora aprovada ainda.',
      'Nenhum envio nos últimos 12 meses.',
      'Nenhum certificado processado ainda.',
    ]);
    expect(fixture.debugElement.query(By.css('[data-testid="alunos-sem-carga"]'))).toBeNull();
  });

  it('mostra o esqueleto dos cinco gráficos enquanto carrega', () => {
    criar(new Subject<DashboardCoordenadorResponse>());

    expect(fixture.debugElement.queryAll(By.css('[data-testid="cartao-carregando"]')).length).toBe(5);
    expect(fixture.debugElement.queryAll(By.css('app-grafico')).length).toBe(0);
  });

  it('não mostra os gráficos quando a requisição falha', () => {
    criar(throwError(() => new Error('falhou')));

    expect(fixture.debugElement.queryAll(By.css('app-cartao-painel')).length).toBe(0);
  });
});
