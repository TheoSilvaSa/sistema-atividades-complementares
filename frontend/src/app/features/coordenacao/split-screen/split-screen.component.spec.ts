import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { Subject, of } from 'rxjs';

import { SplitScreenResponse } from '../../../core/models/dto';
import { StatusProtocolo } from '../../../core/models/enums';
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
    extratoService = jasmine.createSpyObj<ExtratoService>('ExtratoService', ['baixarExtratoDoAluno']);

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

  function botao(): HTMLButtonElement {
    return fixture.debugElement.query(By.css('[data-testid="extrato-aluno"]')).nativeElement;
  }

  it('baixa o extrato do aluno do protocolo pelo atalho da auditoria', () => {
    const download = new Subject<void>();
    extratoService.baixarExtratoDoAluno.and.returnValue(download);

    botao().click();
    fixture.detectChanges();

    expect(extratoService.baixarExtratoDoAluno).toHaveBeenCalledOnceWith(DADOS.alunoId);
    expect(botao().disabled).toBeTrue();
    expect(botao().textContent?.trim()).toBe('Gerando extrato…');

    download.complete();
    fixture.detectChanges();

    expect(botao().disabled).toBeFalse();
    expect(botao().textContent?.trim()).toBe('Extrato do aluno');
  });
});
