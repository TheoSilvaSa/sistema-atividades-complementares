import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { of } from 'rxjs';

import { CategoriaResponse } from '../../../core/models/dto';
import { EixoAcademico, ModoCalculoCategoria } from '../../../core/models/enums';
import { CategoriaService } from '../../../core/services/categoria.service';
import { NotificationService } from '../../../core/services/notification.service';
import { CategoriasComponent } from './categorias.component';

const SEMINARIO: CategoriaResponse = {
  id: 1,
  nome: 'Participação em seminários/simpósios na Fatesg',
  tetoHoras: null,
  eixoAcademico: EixoAcademico.ENSINO,
  modoCalculo: ModoCalculoCategoria.HORAS_FIXAS,
  percentualAproveitamento: null,
  horasFixasPorComprovante: 2,
  horasMinimasComprovante: 2,
  horasMaximasComprovante: 4,
  ativa: true,
};

const MONITORIA: CategoriaResponse = {
  ...SEMINARIO,
  id: 2,
  nome: 'Monitoria Acadêmica',
  tetoHoras: 30,
  horasFixasPorComprovante: 30,
  horasMinimasComprovante: 30,
  horasMaximasComprovante: 30,
};

describe('CategoriasComponent', () => {
  let fixture: ComponentFixture<CategoriasComponent>;
  let categoriaService: jasmine.SpyObj<CategoriaService>;
  let notification: jasmine.SpyObj<NotificationService>;

  beforeEach(async () => {
    categoriaService = jasmine.createSpyObj<CategoriaService>('CategoriaService', ['listar', 'criar', 'atualizar', 'alterarStatusAtiva']);
    categoriaService.listar.and.returnValue(of([SEMINARIO, MONITORIA]));
    categoriaService.criar.and.returnValue(of(SEMINARIO));
    categoriaService.atualizar.and.returnValue(of(SEMINARIO));
    notification = jasmine.createSpyObj<NotificationService>('NotificationService', ['sucesso', 'erro']);

    TestBed.configureTestingModule({
      imports: [CategoriasComponent],
      providers: [
        { provide: CategoriaService, useValue: categoriaService },
        { provide: NotificationService, useValue: notification },
      ],
    });
    fixture = TestBed.createComponent(CategoriasComponent);
    fixture.detectChanges();
    await fixture.whenStable();
  });

  function elemento<T extends HTMLElement>(testId: string): T {
    return fixture.debugElement.query(By.css(`[data-testid="${testId}"]`)).nativeElement as T;
  }

  function linhaDaTabela(nome: string): string {
    const linhas = fixture.debugElement.queryAll(By.css('tbody tr')).map((linha) => linha.nativeElement.textContent as string);
    return linhas.find((texto) => texto.includes(nome)) ?? '';
  }

  async function preencherNovaCategoria(teto: number | null): Promise<void> {
    fixture.componentInstance.abrirNovo();
    const formulario = (fixture.componentInstance as unknown as { formulario: Record<string, unknown> }).formulario;
    formulario['nome'] = 'Nova categoria';
    formulario['eixoAcademico'] = EixoAcademico.ENSINO;
    formulario['modoCalculo'] = ModoCalculoCategoria.HORAS_FIXAS;
    formulario['horasFixasPorComprovante'] = 2;
    formulario['tetoHoras'] = teto;
    fixture.detectChanges();
    await fixture.whenStable();
  }

  async function marcarSemLimite(): Promise<void> {
    const checkbox = elemento<HTMLInputElement>('sem-limite');
    checkbox.click();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  it('mostra "Sem limite" na coluna de teto para categoria sem teto e o valor para as demais', () => {
    expect(linhaDaTabela('seminários')).toContain('Sem limite');
    expect(linhaDaTabela('Monitoria')).toContain('30h');
    expect(linhaDaTabela('Monitoria')).not.toContain('Sem limite');
  });

  it('envia teto nulo quando "Sem limite na categoria" está marcado', async () => {
    await preencherNovaCategoria(50);
    await marcarSemLimite();

    expect(elemento<HTMLInputElement>('teto-horas').disabled).toBeTrue();

    fixture.componentInstance.salvar();

    expect(categoriaService.criar).toHaveBeenCalledOnceWith(jasmine.objectContaining({ tetoHoras: null }));
  });

  it('mantém o teto informado quando a categoria tem limite', async () => {
    await preencherNovaCategoria(30);

    fixture.componentInstance.salvar();

    expect(categoriaService.criar).toHaveBeenCalledOnceWith(jasmine.objectContaining({ tetoHoras: 30 }));
  });

  it('exige teto ou "Sem limite na categoria" antes de salvar', async () => {
    await preencherNovaCategoria(null);

    fixture.componentInstance.salvar();

    expect(categoriaService.criar).not.toHaveBeenCalled();
    expect(notification.erro).toHaveBeenCalledWith('Informe o teto da categoria ou marque "Sem limite na categoria".');
  });

  it('abre a edição de categoria sem teto com "Sem limite na categoria" marcado', async () => {
    fixture.componentInstance.abrirEdicao(SEMINARIO);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(elemento<HTMLInputElement>('sem-limite').checked).toBeTrue();
    expect(elemento<HTMLInputElement>('teto-horas').disabled).toBeTrue();

    fixture.componentInstance.salvar();

    expect(categoriaService.atualizar).toHaveBeenCalledOnceWith(1, jasmine.objectContaining({ tetoHoras: null }));
  });
});
