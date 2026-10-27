import { Component, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';

import { AcaoMenu, MenuAcoesComponent } from './menu-acoes.component';

const ITENS: readonly AcaoMenu[] = [
  { id: 'primeira', label: 'Primeira ação' },
  { id: 'segunda', label: 'Segunda ação' },
];

/** Hospeda dois menus com o estado no pai, como as linhas da listagem de alunos. */
@Component({
  standalone: true,
  imports: [MenuAcoesComponent],
  template: `
    <p data-testid="fora">Fora dos menus</p>
    @for (linha of linhas; track linha) {
      <app-menu-acoes
        [itens]="itens"
        [aberto]="aberto() === linha"
        [rotulo]="'Mais ações para ' + linha"
        (alternar)="alternar(linha)"
        (fechar)="fechar(linha)"
        (selecionar)="escolhidas.push(linha + ':' + $event); aberto.set(null)"
      />
    }
  `,
})
class HospedeiroComponent {
  readonly linhas = ['A', 'B'];
  readonly itens = ITENS;
  readonly aberto = signal<string | null>(null);
  readonly escolhidas: string[] = [];

  alternar(linha: string): void {
    this.aberto.update((atual) => (atual === linha ? null : linha));
  }

  fechar(linha: string): void {
    if (this.aberto() === linha) {
      this.aberto.set(null);
    }
  }
}

describe('MenuAcoesComponent', () => {
  let fixture: ComponentFixture<HospedeiroComponent>;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HospedeiroComponent] });
    fixture = TestBed.createComponent(HospedeiroComponent);
    fixture.detectChanges();
    document.body.appendChild(fixture.nativeElement);
  });

  afterEach(() => fixture.nativeElement.remove());

  function botoes(): HTMLButtonElement[] {
    return fixture.debugElement.queryAll(By.css('[data-testid="botao-menu-acoes"]')).map((e) => e.nativeElement);
  }

  function menus(): HTMLElement[] {
    return fixture.debugElement.queryAll(By.css('[role="menu"]')).map((e) => e.nativeElement);
  }

  function itensAbertos(): HTMLButtonElement[] {
    return fixture.debugElement.queryAll(By.css('[role="menuitem"]')).map((e) => e.nativeElement);
  }

  function clicar(elemento: HTMLElement): void {
    elemento.click();
    fixture.detectChanges();
  }

  function tecla(alvo: EventTarget, key: string): void {
    alvo.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true }));
    fixture.detectChanges();
  }

  it('começa fechado, com os atributos de acessibilidade do botão', () => {
    const [botao] = botoes();

    expect(menus().length).toBe(0);
    expect(botao.getAttribute('aria-haspopup')).toBe('menu');
    expect(botao.getAttribute('aria-expanded')).toBe('false');
    expect(botao.getAttribute('aria-label')).toBe('Mais ações para A');
  });

  it('abre com os itens, marca aria-expanded e leva o foco ao primeiro item', () => {
    const [botao] = botoes();

    clicar(botao);

    expect(botao.getAttribute('aria-expanded')).toBe('true');
    expect(menus()[0].id).toBe(botao.getAttribute('aria-controls')!);
    expect(itensAbertos().map((item) => item.textContent?.trim())).toEqual(['Primeira ação', 'Segunda ação']);
    expect(document.activeElement).toBe(itensAbertos()[0]);
  });

  it('fecha ao clicar fora', () => {
    clicar(botoes()[0]);

    clicar(fixture.debugElement.query(By.css('[data-testid="fora"]')).nativeElement);

    expect(menus().length).toBe(0);
  });

  it('fecha com Esc e devolve o foco ao botão', () => {
    const [botao] = botoes();
    clicar(botao);

    tecla(document, 'Escape');

    expect(menus().length).toBe(0);
    expect(document.activeElement).toBe(botao);
  });

  it('fecha ao clicar de novo no botão', () => {
    const [botao] = botoes();
    clicar(botao);

    clicar(botao);

    expect(menus().length).toBe(0);
  });

  it('abrir o menu de outra linha fecha o anterior e deixa só o novo aberto', () => {
    const [botaoA, botaoB] = botoes();
    clicar(botaoA);

    clicar(botaoB);

    expect(menus().length).toBe(1);
    expect(botaoA.getAttribute('aria-expanded')).toBe('false');
    expect(botaoB.getAttribute('aria-expanded')).toBe('true');
  });

  it('navega pelos itens com as setas, Home e End, voltando ao início no fim da lista', () => {
    clicar(botoes()[0]);
    const [primeiro, segundo] = itensAbertos();

    tecla(primeiro, 'ArrowDown');
    expect(document.activeElement).toBe(segundo);
    tecla(segundo, 'ArrowDown');
    expect(document.activeElement).toBe(primeiro);
    tecla(primeiro, 'ArrowUp');
    expect(document.activeElement).toBe(segundo);
    tecla(segundo, 'Home');
    expect(document.activeElement).toBe(primeiro);
    tecla(primeiro, 'End');
    expect(document.activeElement).toBe(segundo);
  });

  it('fecha com Tab', () => {
    clicar(botoes()[0]);

    tecla(itensAbertos()[0], 'Tab');

    expect(menus().length).toBe(0);
  });

  it('ao escolher um item, informa a ação e devolve o foco ao botão', () => {
    const [, botaoB] = botoes();
    clicar(botaoB);

    clicar(itensAbertos()[1]);

    expect(fixture.componentInstance.escolhidas).toEqual(['B:segunda']);
    expect(menus().length).toBe(0);
    expect(document.activeElement).toBe(botaoB);
  });

  it('usa posição fixa para não ser cortado pelo contêiner da tabela', () => {
    clicar(botoes()[0]);

    expect(getComputedStyle(menus()[0]).position).toBe('fixed');
  });
});
