import { WritableSignal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { Subject, of } from 'rxjs';

import { SplitScreenResponse, SugestaoAproveitamentoResponse } from '../../../core/models/dto';
import { StatusPreliminarSugestao, StatusProtocolo } from '../../../core/models/enums';
import { CategoriaService } from '../../../core/services/categoria.service';
import { ExtratoService } from '../../../core/services/extrato.service';
import { NotificationService } from '../../../core/services/notification.service';
import { TriagemService } from '../../../core/services/triagem.service';
import { SplitScreenComponent } from './split-screen.component';

const DADOS: SplitScreenResponse = {
  protocoloId: 10,
  presignedUrl: 'about:blank',
  alunoNome: 'Théo Silva',
  alunoId: 7,
  categoriaId: 3,
  categoriaNome: 'Monitoria',
  status: StatusProtocolo.AGUARDANDO_AUDITORIA,
  motivoRevisao: null,
  nomeAlunoDetectado: 'Théo Silva',
  confiancaNome: 98,
  cargaHorariaDetectada: 20,
  confiancaCargaHoraria: 95,
  dataEvento: '2026-05-10',
  confiancaDataEvento: 90,
  confiancaOcr: 93,
  cargaHorariaAproveitada: null,
  dataAtualizacao: '2026-10-06T12:00:00Z',
  justificativaDecisao: null,
  avaliadoPorNome: null,
};

describe('SplitScreenComponent', () => {
  let fixture: ComponentFixture<SplitScreenComponent>;
  let extratoService: jasmine.SpyObj<ExtratoService>;

  beforeEach(() => {
    const triagemService = jasmine.createSpyObj<TriagemService>('TriagemService', ['splitScreen']);
    triagemService.splitScreen.and.returnValue(of(DADOS));
    const categoriaService = jasmine.createSpyObj<CategoriaService>('CategoriaService', ['listarAtivas']);
    categoriaService.listarAtivas.and.returnValue(of([]));
    extratoService = jasmine.createSpyObj<ExtratoService>('ExtratoService', ['baixarExtratoDoAluno', 'baixarExtratoDoAlunoCsv']);

    TestBed.configureTestingModule({
      imports: [SplitScreenComponent],
      providers: [
        { provide: TriagemService, useValue: triagemService },
        { provide: CategoriaService, useValue: categoriaService },
        { provide: ExtratoService, useValue: extratoService },
        { provide: NotificationService, useValue: jasmine.createSpyObj('NotificationService', ['sucesso', 'erro']) },
        { provide: Router, useValue: jasmine.createSpyObj('Router', ['navigate']) },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ id: '10' }) } } },
      ],
    });
    fixture = TestBed.createComponent(SplitScreenComponent);
    fixture.detectChanges();
  });

  function botao(testId = 'extrato-aluno'): HTMLButtonElement {
    return fixture.debugElement.query(By.css(`[data-testid="${testId}"]`)).nativeElement;
  }

  it('baixa o extrato do aluno do protocolo pelo atalho da auditoria', () => {
    const download = new Subject<void>();
    extratoService.baixarExtratoDoAluno.and.returnValue(download);

    botao().click();
    fixture.detectChanges();

    expect(extratoService.baixarExtratoDoAluno).toHaveBeenCalledOnceWith(DADOS.alunoId);
    expect(botao().disabled).toBeTrue();
    expect(botao().textContent?.trim()).toBe('Gerando…');

    download.complete();
    fixture.detectChanges();

    expect(botao().disabled).toBeFalse();
    expect(botao().textContent?.trim()).toBe('Extrato PDF');
  });

  it('baixa o extrato CSV do aluno do protocolo e bloqueia os dois botões até terminar', () => {
    const download = new Subject<void>();
    extratoService.baixarExtratoDoAlunoCsv.and.returnValue(download);

    botao('extrato-aluno-csv').click();
    fixture.detectChanges();

    expect(extratoService.baixarExtratoDoAlunoCsv).toHaveBeenCalledOnceWith(DADOS.alunoId);
    expect(extratoService.baixarExtratoDoAluno).not.toHaveBeenCalled();
    expect(botao('extrato-aluno-csv').textContent?.trim()).toBe('Gerando…');
    expect(botao('extrato-aluno-csv').disabled).toBeTrue();
    expect(botao().disabled).toBeTrue();

    download.error(new Error('falhou'));
    fixture.detectChanges();

    expect(botao('extrato-aluno-csv').disabled).toBeFalse();
    expect(botao('extrato-aluno-csv').textContent?.trim()).toBe('Extrato CSV');
    expect(botao().disabled).toBeFalse();
  });

  it('mostra o saldo da categoria na simulação, ou "Sem limite" quando a categoria não tem teto', () => {
    const sugestao = (fixture.componentInstance as unknown as { sugestao: WritableSignal<SugestaoAproveitamentoResponse | null> }).sugestao;
    const resposta: SugestaoAproveitamentoResponse = {
      horasAproveitaveisSugeridas: 2,
      statusPreliminar: StatusPreliminarSugestao.SUGERIDO_APROVADO,
      saldoRestanteCategoria: 18,
      saldoRestanteCurso: 98,
    };
    const saldo = () => (fixture.debugElement.query(By.css('[data-testid="saldo-categoria"]')).nativeElement as HTMLElement).textContent;

    sugestao.set(resposta);
    fixture.detectChanges();
    expect(saldo()).toContain('18h');

    sugestao.set({ ...resposta, saldoRestanteCategoria: null });
    fixture.detectChanges();
    expect(saldo()).toContain('Sem limite');
    expect(saldo()).not.toContain('null');
  });
});
