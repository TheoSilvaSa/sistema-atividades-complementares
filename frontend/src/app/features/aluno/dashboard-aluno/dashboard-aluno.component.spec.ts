import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { Subject, of } from 'rxjs';

import { CategoriaProgressoResponse, DashboardAlunoResponse } from '../../../core/models/dto';
import { EixoAcademico, SituacaoAluno } from '../../../core/models/enums';
import { DashboardService } from '../../../core/services/dashboard.service';
import { ExtratoService } from '../../../core/services/extrato.service';
import { DashboardAlunoComponent } from './dashboard-aluno.component';

function categoria(parcial: Partial<CategoriaProgressoResponse>): CategoriaProgressoResponse {
  return {
    categoriaId: 1,
    nome: 'Categoria',
    eixo: EixoAcademico.ENSINO,
    tetoHoras: 40,
    horasAproveitadas: 0,
    horasRestantes: 40,
    limiteAtingido: false,
    limiteComprovantes: null,
    emAnalise: 0,
    ativa: true,
    ...parcial,
  };
}

function painel(parcial: Partial<DashboardAlunoResponse> = {}): DashboardAlunoResponse {
  return {
    cargaHorariaComplementarExigida: 200,
    totalHorasAproveitadas: 75,
    percentualConcluido: 37,
    situacao: SituacaoAluno.PENDENTE,
    horasPorEixo: [
      { eixo: EixoAcademico.ENSINO, horasAproveitadas: 50 },
      { eixo: EixoAcademico.PESQUISA, horasAproveitadas: 0 },
      { eixo: EixoAcademico.EXTENSAO, horasAproveitadas: 25 },
    ],
    categorias: [
      categoria({
        categoriaId: 1,
        nome: 'Participação em seminários/simpósios na Fatesg',
        tetoHoras: null,
        horasAproveitadas: 20,
        horasRestantes: null,
      }),
      categoria({
        categoriaId: 2,
        nome: 'Monitoria Acadêmica',
        tetoHoras: 30,
        horasAproveitadas: 30,
        horasRestantes: 0,
        limiteAtingido: true,
        limiteComprovantes: 1,
      }),
      categoria({ categoriaId: 3, nome: 'Projeto de extensão', eixo: EixoAcademico.EXTENSAO, horasAproveitadas: 25, horasRestantes: 15, emAnalise: 1 }),
      categoria({ categoriaId: 4, nome: 'Visita Técnica', tetoHoras: 20, horasRestantes: 20, limiteComprovantes: 10 }),
      categoria({ categoriaId: 5, nome: 'Categoria antiga', eixo: EixoAcademico.EXTENSAO, horasAproveitadas: 0, emAnalise: 2, ativa: false }),
    ],
    ...parcial,
  };
}

describe('DashboardAlunoComponent', () => {
  let fixture: ComponentFixture<DashboardAlunoComponent>;
  let dashboardService: jasmine.SpyObj<DashboardService>;
  let extratoService: jasmine.SpyObj<ExtratoService>;

  beforeEach(() => {
    dashboardService = jasmine.createSpyObj<DashboardService>('DashboardService', ['dashboardAluno']);
    dashboardService.dashboardAluno.and.returnValue(of(painel()));
    extratoService = jasmine.createSpyObj<ExtratoService>('ExtratoService', ['baixarMeuExtrato', 'baixarMeuExtratoCsv']);

    TestBed.configureTestingModule({
      imports: [DashboardAlunoComponent],
      providers: [
        provideRouter([]),
        { provide: DashboardService, useValue: dashboardService },
        { provide: ExtratoService, useValue: extratoService },
      ],
    });
  });

  function criar(dados: DashboardAlunoResponse = painel()): void {
    dashboardService.dashboardAluno.and.returnValue(of(dados));
    fixture = TestBed.createComponent(DashboardAlunoComponent);
    fixture.detectChanges();
  }

  function botao(testId = 'baixar-meu-extrato'): HTMLButtonElement {
    return fixture.debugElement.query(By.css(`[data-testid="${testId}"]`)).nativeElement;
  }

  function elementos(testId: string): HTMLElement[] {
    return fixture.debugElement.queryAll(By.css(`[data-testid="${testId}"]`)).map((item) => item.nativeElement as HTMLElement);
  }

  function texto(elemento: HTMLElement): string {
    return (elemento.textContent ?? '').replace(/\s+/g, ' ').trim();
  }

  function resumoEixos(): string[] {
    return elementos('resumo-eixo').map((item) =>
      Array.from(item.querySelectorAll('p'))
        .map(texto)
        .join(' '),
    );
  }

  function itemCategoria(nome: string): HTMLElement {
    const item = elementos('categoria-progresso').find((elemento) => elemento.textContent?.includes(nome));
    expect(item).withContext(nome).toBeDefined();
    return item!;
  }

  it('baixa o próprio extrato e bloqueia o botão até o download terminar', () => {
    criar();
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
    criar();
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

  it('mostra "sem limite" sem barra para categoria sem teto', () => {
    criar();
    const semLimite = itemCategoria('seminários/simpósios na Fatesg');

    expect(texto(semLimite)).toContain('20h · sem limite');
    expect(texto(semLimite)).not.toContain('null');
    expect(texto(semLimite)).not.toContain('restam');
    expect(semLimite.querySelector('[data-testid="barra-categoria"]')).toBeNull();
  });

  it('mostra quanto falta nas categorias com limite', () => {
    criar();
    const extensao = itemCategoria('Projeto de extensão');

    expect(texto(extensao)).toContain('25h de 40h · restam 15h');
    expect((extensao.querySelector('[data-testid="barra-categoria"]') as HTMLElement).style.width).toBe('62.5%');
    expect(extensao.querySelector('[data-testid="limite-completo"]')).toBeNull();
  });

  it('mostra barra cheia e "Completo" quando o limite da categoria foi atingido', () => {
    criar();
    const monitoria = itemCategoria('Monitoria Acadêmica');

    expect(texto(monitoria)).toContain('30h de 30h');
    expect(texto(monitoria)).toContain('Completo');
    expect(texto(monitoria)).not.toContain('restam');
    expect((monitoria.querySelector('[data-testid="barra-categoria"]') as HTMLElement).style.width).toBe('100%');
  });

  it('indica "(1 comprovante)" só quando o limite da categoria é de um comprovante', () => {
    criar();

    expect(texto(itemCategoria('Monitoria Acadêmica'))).toContain('(1 comprovante)');
    expect(texto(itemCategoria('Visita Técnica'))).not.toContain('comprovante');
  });

  it('mostra a quantidade em análise sem revelar motivo nem status interno', () => {
    criar();

    expect(elementos('em-analise').map(texto)).toEqual(['1 em análise', '2 em análise']);
    const extensao = texto(itemCategoria('Projeto de extensão'));
    expect(extensao).not.toContain('Revisão');
    expect(extensao).not.toContain('Aguardando');
  });

  it('deixa discretas só as categorias sem horas e sem certificados em análise', () => {
    criar();

    expect(itemCategoria('Visita Técnica').classList).toContain('opacity-60');
    expect(itemCategoria('Projeto de extensão').classList).not.toContain('opacity-60');
    expect(itemCategoria('Categoria antiga').classList).not.toContain('opacity-60');
    expect(texto(itemCategoria('Categoria antiga'))).toContain('· inativa');
  });

  it('agrupa as categorias por eixo e omite eixo sem categorias', () => {
    criar();
    const grupos = elementos('grupo-eixo');

    expect(grupos.map((grupo) => grupo.querySelector('h3')?.textContent?.trim())).toEqual(['Ensino', 'Extensão']);
    expect(grupos[0].querySelectorAll('[data-testid="categoria-progresso"]').length).toBe(3);
    expect(grupos[1].querySelectorAll('[data-testid="categoria-progresso"]').length).toBe(2);
  });

  it('mostra o resumo dos três eixos, inclusive zerado', () => {
    criar();

    expect(resumoEixos()).toEqual(['Ensino 50h', 'Pesquisa 0h', 'Extensão 25h']);
  });

  it('destaca "Carga horária concluída" quando o aluno está apto', () => {
    criar(painel({ totalHorasAproveitadas: 200, percentualConcluido: 100, situacao: SituacaoAluno.APTO }));

    expect(elementos('carga-concluida').length).toBe(1);
    expect(texto(elementos('carga-concluida')[0])).toBe('Carga horária concluída');
    expect(elementos('barra-progresso-geral')[0].classList).toContain('bg-emerald-500');
    expect(elementos('barra-progresso-geral')[0].style.width).toBe('100%');
  });

  it('não mostra o destaque de conclusão enquanto o aluno está pendente', () => {
    criar();

    expect(elementos('carga-concluida').length).toBe(0);
    expect(elementos('barra-progresso-geral')[0].classList).toContain('bg-blue-600');
    expect(elementos('sem-horas').length).toBe(0);
  });

  it('aluno sem envios vê todas as categorias zeradas e o convite para enviar', () => {
    criar(
      painel({
        totalHorasAproveitadas: 0,
        percentualConcluido: 0,
        horasPorEixo: [
          { eixo: EixoAcademico.ENSINO, horasAproveitadas: 0 },
          { eixo: EixoAcademico.PESQUISA, horasAproveitadas: 0 },
          { eixo: EixoAcademico.EXTENSAO, horasAproveitadas: 0 },
        ],
        categorias: [
          categoria({ categoriaId: 1, nome: 'Monitoria Acadêmica', tetoHoras: 30, horasRestantes: 30, limiteComprovantes: 1 }),
          categoria({ categoriaId: 2, nome: 'Projeto de extensão', eixo: EixoAcademico.EXTENSAO }),
        ],
      }),
    );

    expect(texto(elementos('sem-horas')[0])).toContain('Você ainda não tem horas validadas.');
    expect(elementos('categoria-progresso').length).toBe(2);
    expect(elementos('categoria-progresso').every((item) => item.classList.contains('opacity-60'))).toBeTrue();
    expect(texto(itemCategoria('Monitoria Acadêmica'))).toContain('0h de 30h · restam 30h');
    expect(resumoEixos()).toEqual(['Ensino 0h', 'Pesquisa 0h', 'Extensão 0h']);
  });

  it('mostra "Carregando..." enquanto a requisição não termina', () => {
    dashboardService.dashboardAluno.and.returnValue(new Subject<DashboardAlunoResponse>());
    fixture = TestBed.createComponent(DashboardAlunoComponent);
    fixture.detectChanges();

    expect(texto(fixture.nativeElement)).toContain('Carregando...');
    expect(elementos('categoria-progresso').length).toBe(0);
  });

  it('libera o botão quando o download falha', () => {
    criar();
    const download = new Subject<void>();
    extratoService.baixarMeuExtrato.and.returnValue(download);

    botao().click();
    download.error(new Error('falhou'));
    fixture.detectChanges();

    expect(botao().disabled).toBeFalse();
  });
});
