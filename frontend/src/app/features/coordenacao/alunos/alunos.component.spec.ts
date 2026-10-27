import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { Subject, of } from 'rxjs';

import { AlunoResumoResponse } from '../../../core/models/dto';
import { SituacaoAluno } from '../../../core/models/enums';
import { Page } from '../../../core/models/page';
import { AlunosCoordenacaoService } from '../../../core/services/alunos-coordenacao.service';
import { CursoService } from '../../../core/services/curso.service';
import { ExtratoService } from '../../../core/services/extrato.service';
import { AlunosComponent, TAMANHO_PAGINA_ALUNOS } from './alunos.component';
import { CadastroAlunoModalComponent } from './cadastro-aluno-modal.component';
import { RedefinirSenhaModalComponent } from './redefinir-senha-modal.component';

const APTA: AlunoResumoResponse = {
  id: 1,
  nome: 'Ana Apta',
  matricula: '2024001',
  cursoNome: 'Análise e Desenvolvimento de Sistemas',
  cargaHorariaExigida: 100,
  horasAprovadas: 100,
  situacao: SituacaoAluno.APTO,
};

const SEM_CURSO: AlunoResumoResponse = {
  id: 2,
  nome: 'Bruno Sem Curso',
  matricula: null,
  cursoNome: null,
  cargaHorariaExigida: null,
  horasAprovadas: 30,
  situacao: SituacaoAluno.PENDENTE,
};

function pagina(content: AlunoResumoResponse[], number = 0, totalPages = 1): Page<AlunoResumoResponse> {
  return {
    content,
    number,
    totalPages,
    totalElements: content.length,
    size: TAMANHO_PAGINA_ALUNOS,
    first: number === 0,
    last: number === totalPages - 1,
    numberOfElements: content.length,
  };
}

describe('AlunosComponent', () => {
  let fixture: ComponentFixture<AlunosComponent>;
  let alunosService: jasmine.SpyObj<AlunosCoordenacaoService>;
  let extratoService: jasmine.SpyObj<ExtratoService>;

  beforeEach(() => {
    alunosService = jasmine.createSpyObj<AlunosCoordenacaoService>('AlunosCoordenacaoService', ['listar']);
    alunosService.listar.and.returnValue(of(pagina([APTA, SEM_CURSO], 0, 2)));
    extratoService = jasmine.createSpyObj<ExtratoService>('ExtratoService', ['baixarExtratoDoAluno', 'baixarExtratoDoAlunoCsv']);

    TestBed.configureTestingModule({
      imports: [AlunosComponent],
      providers: [
        { provide: AlunosCoordenacaoService, useValue: alunosService },
        { provide: ExtratoService, useValue: extratoService },
        { provide: CursoService, useValue: { listar: () => of([]) } },
        provideRouter([]),
      ],
    });
    fixture = TestBed.createComponent(AlunosComponent);
    fixture.detectChanges();
  });

  function elementos(testId: string): HTMLElement[] {
    return fixture.debugElement.queryAll(By.css(`[data-testid="${testId}"]`)).map((e) => e.nativeElement);
  }

  it('carrega a primeira página e mostra horas, curso e situação de cada aluno', () => {
    expect(alunosService.listar).toHaveBeenCalledOnceWith(0, TAMANHO_PAGINA_ALUNOS, undefined, undefined);

    const linhas = elementos('linha-aluno');
    expect(linhas.length).toBe(2);
    expect(linhas[0].textContent).toContain('Ana Apta');
    expect(linhas[0].textContent).toContain('Análise e Desenvolvimento de Sistemas');
    expect(linhas[1].textContent).toContain('Sem curso vinculado');
    expect(elementos('horas').map((e) => e.textContent?.replace(/\s+/g, ' ').trim())).toEqual([
      '100 / 100 h',
      '30 / — h',
    ]);
    expect(elementos('situacao').map((e) => e.textContent?.trim())).toEqual(['Apto', 'Pendente']);
  });

  it('busca por nome ou matrícula após a pausa na digitação, voltando à primeira página', fakeAsync(() => {
    alunosService.listar.calls.reset();
    const busca = elementos('busca')[0] as HTMLInputElement;

    busca.value = 'ana';
    busca.dispatchEvent(new Event('input'));
    tick(299);
    expect(alunosService.listar).not.toHaveBeenCalled();

    tick(1);
    expect(alunosService.listar).toHaveBeenCalledOnceWith(0, TAMANHO_PAGINA_ALUNOS, 'ana', undefined);
  }));

  it('filtra por situação', fakeAsync(() => {
    alunosService.listar.calls.reset();
    const filtro = elementos('filtro-situacao')[0] as HTMLSelectElement;

    filtro.value = filtro.options[2].value;
    filtro.dispatchEvent(new Event('change'));
    tick();

    expect(alunosService.listar).toHaveBeenCalledOnceWith(0, TAMANHO_PAGINA_ALUNOS, undefined, SituacaoAluno.PENDENTE);
  }));

  it('navega para a próxima página', () => {
    alunosService.listar.calls.reset();

    elementos('proxima-pagina')[0].click();

    expect(alunosService.listar).toHaveBeenCalledOnceWith(1, TAMANHO_PAGINA_ALUNOS, undefined, undefined);
  });

  it('baixa o extrato do aluno da linha e bloqueia o botão enquanto o arquivo é gerado', () => {
    const download = new Subject<void>();
    extratoService.baixarExtratoDoAluno.and.returnValue(download);
    const botao = () => elementos('baixar-extrato')[0] as HTMLButtonElement;

    botao().click();
    fixture.detectChanges();

    expect(extratoService.baixarExtratoDoAluno).toHaveBeenCalledOnceWith(APTA.id);
    expect(botao().disabled).toBeTrue();
    expect(botao().textContent?.trim()).toBe('Gerando…');
    expect((elementos('baixar-extrato')[1] as HTMLButtonElement).disabled).toBeFalse();

    download.complete();
    fixture.detectChanges();

    expect(botao().disabled).toBeFalse();
    expect(botao().textContent?.trim()).toBe('Extrato PDF');
  });

  it('baixa o extrato CSV do aluno da linha e bloqueia só os botões dessa linha', () => {
    const download = new Subject<void>();
    extratoService.baixarExtratoDoAlunoCsv.and.returnValue(download);
    const botaoCsv = () => elementos('baixar-extrato-csv')[0] as HTMLButtonElement;
    const botaoPdf = () => elementos('baixar-extrato')[0] as HTMLButtonElement;

    botaoCsv().click();
    fixture.detectChanges();

    expect(extratoService.baixarExtratoDoAlunoCsv).toHaveBeenCalledOnceWith(APTA.id);
    expect(extratoService.baixarExtratoDoAluno).not.toHaveBeenCalled();
    expect(botaoCsv().disabled).toBeTrue();
    expect(botaoCsv().textContent?.trim()).toBe('Gerando…');
    expect(botaoPdf().disabled).toBeTrue();
    expect(botaoPdf().textContent?.trim()).toBe('Extrato PDF');
    expect((elementos('baixar-extrato-csv')[1] as HTMLButtonElement).disabled).toBeFalse();

    download.complete();
    fixture.detectChanges();

    expect(botaoCsv().disabled).toBeFalse();
    expect(botaoCsv().textContent?.trim()).toBe('Extrato CSV');
    expect(botaoPdf().disabled).toBeFalse();
  });

  it('libera o botão quando o download falha', () => {
    const download = new Subject<void>();
    extratoService.baixarExtratoDoAluno.and.returnValue(download);

    (elementos('baixar-extrato')[0] as HTMLButtonElement).click();
    download.error(new Error('falhou'));
    fixture.detectChanges();

    expect((elementos('baixar-extrato')[0] as HTMLButtonElement).disabled).toBeFalse();
  });

  it('abre o cadastro pelo botão "Novo aluno" sem alterar as linhas da listagem', () => {
    expect(fixture.debugElement.query(By.directive(CadastroAlunoModalComponent))).toBeNull();

    elementos('novo-aluno')[0].click();
    fixture.detectChanges();

    expect(fixture.debugElement.query(By.directive(CadastroAlunoModalComponent))).not.toBeNull();
    expect(elementos('linha-aluno')[0].querySelectorAll('button').length).toBe(3);
  });

  it('ao fechar depois de cadastrar, fecha o modal e recarrega a listagem com a página e os filtros atuais', () => {
    elementos('proxima-pagina')[0].click();
    elementos('novo-aluno')[0].click();
    fixture.detectChanges();
    alunosService.listar.calls.reset();

    fixture.debugElement.query(By.directive(CadastroAlunoModalComponent)).componentInstance.fechar.emit(true);
    fixture.detectChanges();

    expect(fixture.debugElement.query(By.directive(CadastroAlunoModalComponent))).toBeNull();
    expect(alunosService.listar).toHaveBeenCalledOnceWith(1, TAMANHO_PAGINA_ALUNOS, undefined, undefined);
  });

  it('ao cancelar o cadastro, fecha o modal sem recarregar a listagem', () => {
    elementos('novo-aluno')[0].click();
    fixture.detectChanges();
    alunosService.listar.calls.reset();

    fixture.debugElement.query(By.directive(CadastroAlunoModalComponent)).componentInstance.fechar.emit(false);
    fixture.detectChanges();

    expect(fixture.debugElement.query(By.directive(CadastroAlunoModalComponent))).toBeNull();
    expect(alunosService.listar).not.toHaveBeenCalled();
  });

  it('cada linha tem o menu "⋮" depois dos botões de extrato, que continuam iguais', () => {
    const linhas = elementos('linha-aluno');

    for (const linha of linhas) {
      const botoes = Array.from(linha.querySelectorAll('button'));
      expect(botoes.map((b) => b.getAttribute('data-testid'))).toEqual([
        'baixar-extrato',
        'baixar-extrato-csv',
        'botao-menu-acoes',
      ]);
    }
    expect(elementos('botao-menu-acoes')[0].getAttribute('aria-label')).toBe('Mais ações para Ana Apta');
  });

  it('o menu tem só a ação "Redefinir senha" e abrir o de outra linha fecha o anterior', () => {
    const [menuAna, menuBruno] = elementos('botao-menu-acoes');

    menuAna.click();
    fixture.detectChanges();
    expect(elementos('menu-acoes').length).toBe(1);
    expect(fixture.debugElement.queryAll(By.css('[role="menuitem"]')).map((e) => e.nativeElement.textContent.trim())).toEqual([
      'Redefinir senha',
    ]);

    menuBruno.click();
    fixture.detectChanges();
    expect(elementos('menu-acoes').length).toBe(1);
    expect(menuAna.getAttribute('aria-expanded')).toBe('false');
    expect(menuBruno.getAttribute('aria-expanded')).toBe('true');
  });

  it('"Redefinir senha" fecha o menu e abre a confirmação para o aluno da linha', () => {
    elementos('botao-menu-acoes')[1].click();
    fixture.detectChanges();

    elementos('acao-redefinir-senha')[0].click();
    fixture.detectChanges();

    expect(elementos('menu-acoes').length).toBe(0);
    const modal = fixture.debugElement.query(By.directive(RedefinirSenhaModalComponent));
    expect(modal.componentInstance.aluno).toBe(SEM_CURSO);
    expect(elementos('confirmacao-redefinicao')[0].textContent).toContain('Bruno Sem Curso');
  });

  it('ao fechar a redefinição, fecha o modal sem recarregar a listagem', () => {
    elementos('botao-menu-acoes')[0].click();
    fixture.detectChanges();
    elementos('acao-redefinir-senha')[0].click();
    fixture.detectChanges();
    alunosService.listar.calls.reset();

    fixture.debugElement.query(By.directive(RedefinirSenhaModalComponent)).componentInstance.fechar.emit();
    fixture.detectChanges();

    expect(fixture.debugElement.query(By.directive(RedefinirSenhaModalComponent))).toBeNull();
    expect(alunosService.listar).not.toHaveBeenCalled();
  });

  it('mostra mensagem quando nenhum aluno é encontrado', () => {
    alunosService.listar.and.returnValue(of(pagina([])));
    fixture = TestBed.createComponent(AlunosComponent);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Nenhum aluno encontrado.');
  });
});
