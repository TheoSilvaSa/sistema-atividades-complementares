import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { Subject, of, throwError } from 'rxjs';

import { AlunoCadastradoResponse, CursoResponse } from '../../../core/models/dto';
import { AlunosCoordenacaoService } from '../../../core/services/alunos-coordenacao.service';
import { CursoService } from '../../../core/services/curso.service';
import { CadastroAlunoModalComponent } from './cadastro-aluno-modal.component';

const CURSOS: CursoResponse[] = [
  { id: 2, nome: 'Sistemas de Informação', cargaHorariaComplementarExigida: 120 },
  { id: 1, nome: 'Análise e Desenvolvimento de Sistemas', cargaHorariaComplementarExigida: 200 },
];

const CADASTRADO: AlunoCadastradoResponse = {
  id: 10,
  nome: 'Maria Souza',
  email: 'maria@teste.com',
  matricula: '2026001',
  cursoId: 1,
  cursoNome: 'Análise e Desenvolvimento de Sistemas',
  senhaProvisoria: 'Kx7mPq2rTz9w',
};

describe('CadastroAlunoModalComponent', () => {
  let fixture: ComponentFixture<CadastroAlunoModalComponent>;
  let alunosService: jasmine.SpyObj<AlunosCoordenacaoService>;
  let cursoService: jasmine.SpyObj<CursoService>;
  let fechamentos: boolean[];

  function criar(cursos: CursoResponse[] = CURSOS): void {
    cursoService.listar.and.returnValue(of(cursos));
    fixture = TestBed.createComponent(CadastroAlunoModalComponent);
    fechamentos = [];
    fixture.componentInstance.fechar.subscribe((cadastrou) => fechamentos.push(cadastrou));
    fixture.detectChanges();
  }

  beforeEach(() => {
    alunosService = jasmine.createSpyObj<AlunosCoordenacaoService>('AlunosCoordenacaoService', ['cadastrar']);
    cursoService = jasmine.createSpyObj<CursoService>('CursoService', ['listar']);

    TestBed.configureTestingModule({
      imports: [CadastroAlunoModalComponent],
      providers: [
        { provide: AlunosCoordenacaoService, useValue: alunosService },
        { provide: CursoService, useValue: cursoService },
        provideRouter([]),
      ],
    });
  });

  function elemento<T extends HTMLElement = HTMLElement>(testId: string): T | null {
    return fixture.debugElement.query(By.css(`[data-testid="${testId}"]`))?.nativeElement ?? null;
  }

  function digitar(testId: string, valor: string): void {
    const campo = elemento<HTMLInputElement>(testId)!;
    campo.value = valor;
    campo.dispatchEvent(new Event('input'));
  }

  function selecionarCurso(indice: number): void {
    const select = elemento<HTMLSelectElement>('campo-curso')!;
    select.value = select.options[indice].value;
    select.dispatchEvent(new Event('change'));
  }

  function preencher(): void {
    digitar('campo-nome', ' Maria Souza ');
    digitar('campo-email', ' Maria@Teste.com ');
    digitar('campo-matricula', ' 2026001 ');
    selecionarCurso(1);
    fixture.detectChanges();
  }

  function enviar(): void {
    elemento<HTMLButtonElement>('salvar-cadastro')!.click();
    fixture.detectChanges();
  }

  function erroHttp(status: number, corpo: object): HttpErrorResponse {
    return new HttpErrorResponse({ status, error: { status, ...corpo } });
  }

  it('lista os cursos cadastrados em ordem alfabética no dropdown', fakeAsync(() => {
    criar();
    tick();

    const opcoes = Array.from(elemento<HTMLSelectElement>('campo-curso')!.options).map((o) => o.textContent?.trim());
    expect(opcoes).toEqual(['Selecione o curso', 'Análise e Desenvolvimento de Sistemas', 'Sistemas de Informação']);
  }));

  it('sem cursos cadastrados, avisa e desabilita o cadastro', () => {
    criar([]);

    expect(elemento('sem-cursos')?.textContent).toContain('Nenhum curso cadastrado.');
    expect(elemento('campo-curso')).toBeNull();
    expect(elemento<HTMLButtonElement>('salvar-cadastro')!.disabled).toBeTrue();
  });

  it('valida os campos obrigatórios sem chamar o back-end', fakeAsync(() => {
    criar();
    tick();

    enviar();

    expect(alunosService.cadastrar).not.toHaveBeenCalled();
    expect(elemento('erro-nome')?.textContent).toContain('Informe o nome.');
    expect(elemento('erro-email')?.textContent).toContain('Informe o e-mail.');
    expect(elemento('erro-matricula')?.textContent).toContain('Informe a matrícula.');
    expect(elemento('erro-curso')?.textContent).toContain('Selecione o curso.');
  }));

  it('valida o formato do e-mail e da matrícula', fakeAsync(() => {
    criar();
    tick();
    preencher();
    digitar('campo-email', 'sem-arroba');
    digitar('campo-matricula', '2026 001');
    fixture.detectChanges();

    enviar();

    expect(alunosService.cadastrar).not.toHaveBeenCalled();
    expect(elemento('erro-email')?.textContent).toContain('E-mail inválido.');
    expect(elemento('erro-matricula')?.textContent).toContain('Use apenas letras, números, ponto, hífen ou barra.');
  }));

  it('envia os dados normalizados e mostra a senha uma única vez, com aviso', fakeAsync(() => {
    alunosService.cadastrar.and.returnValue(of(CADASTRADO));
    criar();
    tick();
    preencher();

    enviar();
    tick();
    fixture.detectChanges();

    expect(alunosService.cadastrar).toHaveBeenCalledOnceWith({
      nome: 'Maria Souza',
      email: 'maria@teste.com',
      matricula: '2026001',
      cursoId: 1,
    });
    expect(elemento('campo-nome')).toBeNull();
    expect(elemento<HTMLInputElement>('senha-provisoria')!.value).toBe('Kx7mPq2rTz9w');
    expect(elemento<HTMLInputElement>('senha-provisoria')!.readOnly).toBeTrue();
    expect(elemento('aviso-senha')?.textContent).toContain('Esta senha não será exibida novamente.');
    expect(fechamentos).toEqual([]);
  }));

  it('ao fechar o passo da senha, descarta a senha e avisa que houve cadastro', fakeAsync(() => {
    alunosService.cadastrar.and.returnValue(of(CADASTRADO));
    criar();
    tick();
    preencher();
    enviar();
    fixture.detectChanges();

    elemento<HTMLButtonElement>('fechar-senha')!.click();
    fixture.detectChanges();

    expect(fechamentos).toEqual([true]);
    expect(elemento('senha-provisoria')).toBeNull();
    expect(fixture.nativeElement.textContent).not.toContain('Kx7mPq2rTz9w');
  }));

  it('não fecha por Esc nem por clique no fundo', fakeAsync(() => {
    alunosService.cadastrar.and.returnValue(of(CADASTRADO));
    criar();
    tick();
    preencher();
    enviar();
    fixture.detectChanges();

    const dialogo = fixture.debugElement.query(By.css('[role="dialog"]')).nativeElement as HTMLElement;
    dialogo.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    (dialogo.parentElement as HTMLElement).click();
    fixture.detectChanges();

    expect(fechamentos).toEqual([]);
    expect(elemento('senha-provisoria')).not.toBeNull();
  }));

  it('copia a senha para a área de transferência', fakeAsync(() => {
    alunosService.cadastrar.and.returnValue(of(CADASTRADO));
    const escrita = spyOn(navigator.clipboard, 'writeText').and.resolveTo();
    criar();
    tick();
    preencher();
    enviar();
    fixture.detectChanges();

    elemento<HTMLButtonElement>('copiar-senha')!.click();
    tick();
    fixture.detectChanges();

    expect(escrita).toHaveBeenCalledOnceWith('Kx7mPq2rTz9w');
    expect(elemento('copiar-senha')?.textContent?.trim()).toBe('Copiada!');
    expect(elemento('falha-copiar')).toBeNull();
  }));

  it('quando a cópia falha, seleciona a senha e orienta a copiar manualmente', fakeAsync(() => {
    alunosService.cadastrar.and.returnValue(of(CADASTRADO));
    spyOn(navigator.clipboard, 'writeText').and.rejectWith(new Error('negado'));
    criar();
    tick();
    preencher();
    enviar();
    fixture.detectChanges();

    elemento<HTMLButtonElement>('copiar-senha')!.click();
    tick();
    fixture.detectChanges();

    const campo = elemento<HTMLInputElement>('senha-provisoria')!;
    expect(elemento('falha-copiar')?.textContent).toContain('copie com Ctrl+C');
    expect(campo.selectionStart).toBe(0);
    expect(campo.selectionEnd).toBe('Kx7mPq2rTz9w'.length);
  }));

  it('mostra e-mail duplicado no campo, mantendo o que foi digitado', fakeAsync(() => {
    const mensagem = 'Já existe um usuário cadastrado com este e-mail.';
    alunosService.cadastrar.and.returnValue(throwError(() => erroHttp(422, { detail: mensagem, errors: { email: mensagem } })));
    criar();
    tick();
    preencher();

    enviar();
    tick();
    fixture.detectChanges();

    expect(elemento('erro-email')?.textContent).toContain(mensagem);
    expect(elemento('erro-matricula')).toBeNull();
    expect(elemento('erro-servidor')).toBeNull();
    expect(elemento<HTMLInputElement>('campo-nome')!.value).toBe(' Maria Souza ');
    expect(elemento<HTMLInputElement>('campo-email')!.value).toBe('Maria@Teste.com');
    expect(elemento<HTMLInputElement>('campo-matricula')!.value).toBe(' 2026001 ');
    expect(elemento<HTMLSelectElement>('campo-curso')!.selectedIndex).toBe(1);
  }));

  it('mostra matrícula duplicada no campo', fakeAsync(() => {
    const mensagem = 'Já existe um usuário cadastrado com esta matrícula.';
    alunosService.cadastrar.and.returnValue(throwError(() => erroHttp(422, { detail: mensagem, errors: { matricula: mensagem } })));
    criar();
    tick();
    preencher();

    enviar();

    expect(elemento('erro-matricula')?.textContent).toContain(mensagem);
    expect(elemento('erro-email')).toBeNull();
  }));

  it('mostra os erros de validação do back-end (400) nos campos', fakeAsync(() => {
    alunosService.cadastrar.and.returnValue(
      throwError(() => erroHttp(400, { detail: 'Um ou mais campos são inválidos.', errors: { nome: 'Nome deve ter no máximo 150 caracteres' } })),
    );
    criar();
    tick();
    preencher();

    enviar();

    expect(elemento('erro-nome')?.textContent).toContain('Nome deve ter no máximo 150 caracteres');
  }));

  it('mostra mensagem genérica em erro inesperado e nada em 401', fakeAsync(() => {
    criar();
    tick();
    preencher();

    alunosService.cadastrar.and.returnValue(throwError(() => erroHttp(500, { detail: 'Erro interno inesperado.' })));
    enviar();
    expect(elemento('erro-servidor')?.textContent).toContain('Não foi possível cadastrar o aluno. Tente novamente.');

    alunosService.cadastrar.and.returnValue(throwError(() => erroHttp(401, {})));
    enviar();
    expect(elemento('erro-servidor')).toBeNull();
  }));

  it('desabilita o envio enquanto o cadastro está em andamento', fakeAsync(() => {
    const resposta = new Subject<AlunoCadastradoResponse>();
    alunosService.cadastrar.and.returnValue(resposta);
    criar();
    tick();
    preencher();

    enviar();

    expect(elemento<HTMLButtonElement>('salvar-cadastro')!.disabled).toBeTrue();
    expect(elemento('salvar-cadastro')?.textContent?.trim()).toBe('Cadastrando...');
    expect(elemento<HTMLButtonElement>('cancelar-cadastro')!.disabled).toBeTrue();
  }));

  it('cancela sem cadastrar', fakeAsync(() => {
    criar();
    tick();

    elemento<HTMLButtonElement>('cancelar-cadastro')!.click();

    expect(fechamentos).toEqual([false]);
    expect(alunosService.cadastrar).not.toHaveBeenCalled();
  }));
});
