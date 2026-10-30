import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { Subject, of, throwError } from 'rxjs';

import { AlunoResumoResponse, StatusContaResponse } from '../../../core/models/dto';
import { SituacaoAluno } from '../../../core/models/enums';
import { AlunosCoordenacaoService } from '../../../core/services/alunos-coordenacao.service';
import { StatusContaModalComponent } from './status-conta-modal.component';

const ATIVO: AlunoResumoResponse = {
  id: 7,
  nome: 'Maria Souza',
  matricula: '2026-001',
  cursoNome: 'ADS',
  cargaHorariaExigida: 100,
  horasAprovadas: 20,
  situacao: SituacaoAluno.PENDENTE,
  ativo: true,
};

const INATIVO: AlunoResumoResponse = { ...ATIVO, ativo: false };

function status(ativo: boolean): StatusContaResponse {
  return { id: 7, nome: 'Maria Souza', email: 'maria@teste.com', matricula: '2026-001', ativo };
}

describe('StatusContaModalComponent', () => {
  let fixture: ComponentFixture<StatusContaModalComponent>;
  let alunosService: jasmine.SpyObj<AlunosCoordenacaoService>;
  let emitidos: (StatusContaResponse | null)[];

  function iniciar(aluno: AlunoResumoResponse): void {
    alunosService = jasmine.createSpyObj<AlunosCoordenacaoService>('AlunosCoordenacaoService', ['inativar', 'reativar']);
    TestBed.configureTestingModule({
      imports: [StatusContaModalComponent],
      providers: [{ provide: AlunosCoordenacaoService, useValue: alunosService }],
    });
    fixture = TestBed.createComponent(StatusContaModalComponent);
    fixture.componentInstance.aluno = aluno;
    emitidos = [];
    fixture.componentInstance.fechar.subscribe((valor) => emitidos.push(valor));
    fixture.detectChanges();
  }

  function elemento(testId: string): HTMLElement | null {
    return fixture.debugElement.query(By.css(`[data-testid="${testId}"]`))?.nativeElement ?? null;
  }

  function confirmar(): void {
    elemento('confirmar-status-conta')!.click();
    fixture.detectChanges();
  }

  it('na conta ativa, pede confirmação para inativar avisando da perda de acesso e da manutenção dos dados', () => {
    iniciar(ATIVO);

    expect(elemento('confirmacao-status-conta')!.textContent!.replace(/\s+/g, ' ').trim()).toBe(
      'Inativar a conta de Maria Souza? O aluno perderá o acesso imediatamente. Os dados serão mantidos.',
    );
    expect(elemento('confirmar-status-conta')!.textContent!.trim()).toBe('Inativar conta');
  });

  it('ao confirmar a inativação, chama o back-end e emite o novo estado', () => {
    iniciar(ATIVO);
    alunosService.inativar.and.returnValue(of(status(false)));

    confirmar();

    expect(alunosService.inativar).toHaveBeenCalledOnceWith(7);
    expect(alunosService.reativar).not.toHaveBeenCalled();
    expect(emitidos).toEqual([status(false)]);
  });

  it('na conta inativa, oferece a reativação com a mesma senha', () => {
    iniciar(INATIVO);
    alunosService.reativar.and.returnValue(of(status(true)));

    expect(elemento('confirmacao-status-conta')!.textContent).toContain('voltará a entrar com a mesma senha');
    confirmar();

    expect(alunosService.reativar).toHaveBeenCalledOnceWith(7);
    expect(emitidos).toEqual([status(true)]);
  });

  it('desabilita os botões enquanto envia', () => {
    iniciar(ATIVO);
    alunosService.inativar.and.returnValue(new Subject<StatusContaResponse>());

    confirmar();

    expect((elemento('confirmar-status-conta') as HTMLButtonElement).disabled).toBeTrue();
    expect((elemento('cancelar-status-conta') as HTMLButtonElement).disabled).toBeTrue();
    expect(elemento('confirmar-status-conta')!.textContent!.trim()).toBe('Salvando...');
  });

  it('mostra o erro no próprio modal e continua aberto', () => {
    iniciar(ATIVO);
    alunosService.inativar.and.returnValue(throwError(() => new HttpErrorResponse({ status: 404 })));

    confirmar();

    expect(elemento('erro-servidor')!.textContent).toContain('Aluno não encontrado');
    expect(emitidos).toEqual([]);
  });

  it('não mostra erro em 401, que fica com o SessaoService', () => {
    iniciar(ATIVO);
    alunosService.inativar.and.returnValue(throwError(() => new HttpErrorResponse({ status: 401 })));

    confirmar();

    expect(elemento('erro-servidor')).toBeNull();
  });

  it('Cancelar emite null sem chamar o back-end', () => {
    iniciar(ATIVO);

    elemento('cancelar-status-conta')!.click();

    expect(emitidos).toEqual([null]);
    expect(alunosService.inativar).not.toHaveBeenCalled();
  });
});
