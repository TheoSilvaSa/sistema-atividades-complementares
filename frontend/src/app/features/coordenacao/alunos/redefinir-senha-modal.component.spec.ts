import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { Subject, of, throwError } from 'rxjs';

import { AlunoResumoResponse, SenhaRedefinidaResponse } from '../../../core/models/dto';
import { SituacaoAluno } from '../../../core/models/enums';
import { AlunosCoordenacaoService } from '../../../core/services/alunos-coordenacao.service';
import { RedefinirSenhaModalComponent } from './redefinir-senha-modal.component';

const ALUNO: AlunoResumoResponse = {
  id: 7,
  nome: 'Maria Souza',
  matricula: '2026001',
  cursoNome: 'ADS',
  cargaHorariaExigida: 200,
  horasAprovadas: 40,
  situacao: SituacaoAluno.PENDENTE,
  ativo: true,
};

const RESULTADO: SenhaRedefinidaResponse = {
  id: 7,
  nome: 'Maria Souza',
  email: 'maria@teste.com',
  matricula: '2026001',
  senhaProvisoria: 'Kx7mPq2rTz9w',
};

describe('RedefinirSenhaModalComponent', () => {
  let fixture: ComponentFixture<RedefinirSenhaModalComponent>;
  let alunosService: jasmine.SpyObj<AlunosCoordenacaoService>;
  let fechou: number;

  beforeEach(() => {
    alunosService = jasmine.createSpyObj<AlunosCoordenacaoService>('AlunosCoordenacaoService', ['redefinirSenha']);
    alunosService.redefinirSenha.and.returnValue(of(RESULTADO));
    TestBed.configureTestingModule({
      imports: [RedefinirSenhaModalComponent],
      providers: [{ provide: AlunosCoordenacaoService, useValue: alunosService }],
    });
    fixture = TestBed.createComponent(RedefinirSenhaModalComponent);
    fixture.componentRef.setInput('aluno', ALUNO);
    fechou = 0;
    fixture.componentInstance.fechar.subscribe(() => fechou++);
    fixture.detectChanges();
    document.body.appendChild(fixture.nativeElement);
  });

  afterEach(() => fixture.nativeElement.remove());

  function elemento<T extends HTMLElement = HTMLElement>(testId: string): T | null {
    return fixture.debugElement.query(By.css(`[data-testid="${testId}"]`))?.nativeElement ?? null;
  }

  function clicar(testId: string): void {
    elemento(testId)!.click();
    fixture.detectChanges();
  }

  it('pede confirmação com o nome do aluno, sem chamar o back-end', () => {
    expect(elemento('confirmacao-redefinicao')?.textContent?.replace(/\s+/g, ' ').trim()).toBe(
      'Gerar nova senha para Maria Souza? A senha atual deixará de funcionar e o aluno terá que trocá-la no próximo acesso.',
    );
    expect(alunosService.redefinirSenha).not.toHaveBeenCalled();
  });

  it('cancelar fecha sem redefinir', () => {
    clicar('cancelar-redefinicao');

    expect(fechou).toBe(1);
    expect(alunosService.redefinirSenha).not.toHaveBeenCalled();
  });

  it('ao confirmar, redefine e mostra a senha uma única vez em campo somente leitura', () => {
    clicar('confirmar-redefinicao');

    expect(alunosService.redefinirSenha).toHaveBeenCalledOnceWith(7);
    const campo = elemento<HTMLInputElement>('senha-provisoria')!;
    expect(campo.value).toBe('Kx7mPq2rTz9w');
    expect(campo.readOnly).toBeTrue();
    expect(elemento('aviso-senha')?.textContent).toContain('Esta senha não será exibida novamente.');
    expect(elemento('confirmacao-redefinicao')).toBeNull();
    expect(document.activeElement).toBe(elemento('copiar-senha'));
  });

  it('desabilita os botões enquanto gera a senha e não envia duas vezes', () => {
    const resposta = new Subject<SenhaRedefinidaResponse>();
    alunosService.redefinirSenha.and.returnValue(resposta);

    clicar('confirmar-redefinicao');
    fixture.componentInstance.confirmar();

    expect(alunosService.redefinirSenha).toHaveBeenCalledTimes(1);
    expect(elemento<HTMLButtonElement>('confirmar-redefinicao')!.disabled).toBeTrue();
    expect(elemento<HTMLButtonElement>('cancelar-redefinicao')!.disabled).toBeTrue();
    expect(elemento('confirmar-redefinicao')?.textContent?.trim()).toBe('Gerando...');
  });

  it('copia a senha para a área de transferência', fakeAsync(() => {
    const escrita = spyOn(navigator.clipboard, 'writeText').and.resolveTo();
    clicar('confirmar-redefinicao');

    clicar('copiar-senha');
    tick();
    fixture.detectChanges();

    expect(escrita).toHaveBeenCalledOnceWith('Kx7mPq2rTz9w');
    expect(elemento('copiar-senha')?.textContent?.trim()).toBe('Copiada!');
  }));

  it('quando a cópia falha, seleciona a senha e orienta a copiar manualmente', fakeAsync(() => {
    spyOn(navigator.clipboard, 'writeText').and.rejectWith(new Error('negado'));
    clicar('confirmar-redefinicao');

    clicar('copiar-senha');
    tick();
    fixture.detectChanges();

    const campo = elemento<HTMLInputElement>('senha-provisoria')!;
    expect(elemento('falha-copiar')?.textContent).toContain('copie com Ctrl+C');
    expect(document.activeElement).toBe(campo);
    expect(campo.selectionEnd! - campo.selectionStart!).toBe('Kx7mPq2rTz9w'.length);
  }));

  it('não fecha por Esc nem por clique no fundo, só pelo botão Fechar', () => {
    clicar('confirmar-redefinicao');

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    (fixture.nativeElement.querySelector('.fixed') as HTMLElement).click();
    fixture.detectChanges();
    expect(fechou).toBe(0);
    expect(elemento('senha-provisoria')).not.toBeNull();

    clicar('fechar-senha');
    expect(fechou).toBe(1);
  });

  it('mostra o erro no próprio modal e permite tentar de novo', () => {
    alunosService.redefinirSenha.and.returnValue(
      throwError(() => new HttpErrorResponse({ status: 404, error: { status: 404, detail: 'Aluno não encontrado: id=7' } })),
    );

    clicar('confirmar-redefinicao');

    expect(elemento('erro-servidor')?.textContent?.trim()).toBe(
      'Aluno não encontrado. Atualize a listagem e tente novamente.',
    );
    expect(elemento<HTMLButtonElement>('confirmar-redefinicao')!.disabled).toBeFalse();
    expect(elemento('senha-provisoria')).toBeNull();
  });

  it('mostra mensagem genérica em erro inesperado e nada em 401', () => {
    alunosService.redefinirSenha.and.returnValue(throwError(() => new HttpErrorResponse({ status: 500 })));
    clicar('confirmar-redefinicao');
    expect(elemento('erro-servidor')?.textContent?.trim()).toBe('Não foi possível redefinir a senha. Tente novamente.');

    alunosService.redefinirSenha.and.returnValue(throwError(() => new HttpErrorResponse({ status: 401 })));
    clicar('confirmar-redefinicao');
    expect(elemento('erro-servidor')).toBeNull();
  });

  it('descarta a senha ao ser destruído', () => {
    clicar('confirmar-redefinicao');

    fixture.destroy();

    expect(fixture.nativeElement.textContent).not.toContain('Kx7mPq2rTz9w');
  });
});
