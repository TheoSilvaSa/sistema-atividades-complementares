import { Component } from '@angular/core';
import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { FormsModule } from '@angular/forms';
import { By } from '@angular/platform-browser';

import { CategoriaResponse } from '../../../core/models/dto';
import { EixoAcademico, ModoCalculoCategoria } from '../../../core/models/enums';
import { CategoriaSelectComponent } from './categoria-select.component';

const CATEGORIAS: CategoriaResponse[] = [
  {
    id: 1,
    nome: 'Participação em seminários',
    tetoHoras: 40,
    eixoAcademico: EixoAcademico.ENSINO,
    modoCalculo: ModoCalculoCategoria.PERCENTUAL,
    percentualAproveitamento: 50,
    horasFixasPorComprovante: null,
    horasMinimasComprovante: null,
    horasMaximasComprovante: null,
    ativa: true,
  },
  {
    id: 2,
    nome: 'Doação de sangue',
    tetoHoras: 5,
    eixoAcademico: EixoAcademico.EXTENSAO,
    modoCalculo: ModoCalculoCategoria.HORAS_FIXAS,
    percentualAproveitamento: null,
    horasFixasPorComprovante: 5,
    horasMinimasComprovante: null,
    horasMaximasComprovante: null,
    ativa: true,
  },
  {
    id: 3,
    nome: 'Curso Udemy',
    tetoHoras: 20,
    eixoAcademico: EixoAcademico.ENSINO,
    modoCalculo: ModoCalculoCategoria.PERCENTUAL,
    percentualAproveitamento: 100,
    horasFixasPorComprovante: null,
    horasMinimasComprovante: null,
    horasMaximasComprovante: null,
    ativa: true,
  },
  {
    id: 4,
    nome: 'Seminários na Fatesg',
    tetoHoras: null,
    eixoAcademico: EixoAcademico.ENSINO,
    modoCalculo: ModoCalculoCategoria.HORAS_FIXAS,
    percentualAproveitamento: null,
    horasFixasPorComprovante: 2,
    horasMinimasComprovante: 2,
    horasMaximasComprovante: 4,
    ativa: true,
  },
];

@Component({
  standalone: true,
  imports: [FormsModule, CategoriaSelectComponent],
  template: `<app-categoria-select [categorias]="categorias" [(ngModel)]="valor" />`,
})
class HostComponent {
  categorias = CATEGORIAS;
  valor: number | null = null;
}

describe('CategoriaSelectComponent', () => {
  let fixture: ComponentFixture<HostComponent>;
  let host: HostComponent;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [HostComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(HostComponent);
    host = fixture.componentInstance;
    document.body.appendChild(fixture.nativeElement);
    fixture.detectChanges();
  });

  afterEach(() => {
    fixture.nativeElement.remove();
  });

  function botao(): HTMLButtonElement {
    return fixture.debugElement.query(By.css('button')).nativeElement as HTMLButtonElement;
  }

  function abrirDropdown(): void {
    botao().click();
    fixture.detectChanges();
  }

  function buscaInput(): HTMLInputElement {
    return fixture.debugElement.query(By.css('input')).nativeElement as HTMLInputElement;
  }

  function opcoes(): HTMLLIElement[] {
    return fixture.debugElement.queryAll(By.css('li[role="option"]')).map((el) => el.nativeElement);
  }

  function digitarBusca(texto: string): void {
    const input = buscaInput();
    input.value = texto;
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
  }

  it('deve abrir o dropdown e focar automaticamente o campo de busca', fakeAsync(() => {
    abrirDropdown();
    tick();
    expect(document.activeElement).toBe(buscaInput());
  }));

  it('deve filtrar categorias ignorando acentos e caixa', () => {
    abrirDropdown();
    digitarBusca('DOACAO');

    const textos = opcoes().map((el) => el.textContent ?? '');
    expect(textos.length).toBe(1);
    expect(textos[0]).toContain('Doação de sangue');
  });

  it('não deve encontrar nada quando o termo não corresponde a nenhuma categoria', () => {
    abrirDropdown();
    digitarBusca('categoria inexistente');

    expect(opcoes().length).toBe(0);
    expect(fixture.nativeElement.textContent).toContain('Nenhuma categoria encontrada');
  });

  it('deve emitir o valor selecionado via ngModel ao clicar em uma opção', () => {
    abrirDropdown();
    opcoes()[1].click();
    fixture.detectChanges();

    expect(host.valor).toBe(2);
  });

  it('deve fechar o dropdown após selecionar uma categoria', () => {
    abrirDropdown();
    opcoes()[0].click();
    fixture.detectChanges();

    expect(fixture.debugElement.query(By.css('input'))).toBeNull();
  });

  it('deve navegar pelas opções com as setas do teclado e selecionar com Enter', () => {
    abrirDropdown();
    const input = buscaInput();

    input.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowDown' }));
    input.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowDown' }));
    input.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter' }));
    fixture.detectChanges();

    expect(host.valor).toBe(3);
  });

  it('deve refletir no botão o valor recebido via writeValue (ngModel) ao inicializar', fakeAsync(() => {
    host.valor = 2;
    fixture.detectChanges();
    tick();
    fixture.detectChanges();

    expect(botao().textContent).toContain('Doação de sangue');
  }));

  it('deve mostrar "sem limite" no detalhe da categoria sem teto e o teto nas demais', () => {
    abrirDropdown();

    const textos = opcoes().map((el) => el.textContent ?? '');
    expect(textos[3]).toContain('2h fixas · sem limite');
    expect(textos[3]).not.toContain('null');
    expect(textos[1]).toContain('5h fixas · teto 5h');
  });

  it('deve fechar o dropdown ao pressionar Escape', () => {
    abrirDropdown();
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    fixture.detectChanges();

    expect(fixture.debugElement.query(By.css('input'))).toBeNull();
  });

  it('focar() dá o foco ao botão sem abrir o dropdown', () => {
    fixture.debugElement.query(By.directive(CategoriaSelectComponent)).componentInstance.focar();
    fixture.detectChanges();

    expect(document.activeElement).toBe(botao());
    expect(fixture.debugElement.query(By.css('input'))).toBeNull();
  });
});
