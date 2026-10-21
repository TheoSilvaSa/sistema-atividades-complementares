import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { VisualizadorDocumentoComponent } from './visualizador-documento.component';

@Component({
  standalone: true,
  imports: [VisualizadorDocumentoComponent],
  template: `
    <button type="button" data-testid="botao-fora" (click)="aberto = true">Fora</button>
    <app-visualizador-documento
      [aberto]="aberto"
      [carregando]="carregando"
      [erro]="erro"
      titulo="Documento original"
      (fechar)="fechamentos = fechamentos + 1; aberto = false"
    />
  `,
})
class HostComponent {
  aberto = false;
  carregando = false;
  erro: string | null = null;
  fechamentos = 0;
}

describe('VisualizadorDocumentoComponent', () => {
  let fixture: ComponentFixture<HostComponent>;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HostComponent] });
    fixture = TestBed.createComponent(HostComponent);
    document.body.appendChild(fixture.nativeElement);
    fixture.detectChanges();
  });

  afterEach(() => fixture.nativeElement.remove());

  function elemento<T extends HTMLElement>(seletor: string): T | null {
    return fixture.nativeElement.querySelector(seletor);
  }

  function abrir(): void {
    fixture.componentInstance.aberto = true;
    fixture.detectChanges();
  }

  it('não renderiza nada quando fechado', () => {
    expect(elemento('[data-testid="visualizador-fundo"]')).toBeNull();
  });

  it('renderiza o diálogo acessível com rótulo e leva o foco para ele', () => {
    abrir();

    const dialogo = elemento('[role="dialog"]')!;
    expect(dialogo.getAttribute('aria-modal')).toBe('true');
    const titulo = document.getElementById(dialogo.getAttribute('aria-labelledby')!);
    expect(titulo?.textContent?.trim()).toBe('Documento original');
    expect(document.activeElement).toBe(dialogo);
  });

  it('devolve o foco ao elemento anterior ao fechar', () => {
    const botaoFora = elemento<HTMLButtonElement>('[data-testid="botao-fora"]')!;
    botaoFora.focus();
    abrir();

    elemento<HTMLButtonElement>('[data-testid="visualizador-fechar"]')!.click();
    fixture.detectChanges();

    expect(fixture.componentInstance.fechamentos).toBe(1);
    expect(document.activeElement).toBe(botaoFora);
  });

  it('fecha pela tecla Esc', () => {
    abrir();

    elemento('[role="dialog"]')!.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));

    expect(fixture.componentInstance.fechamentos).toBe(1);
  });

  it('fecha pelo clique no fundo, mas não pelo clique dentro da janela', () => {
    abrir();

    elemento('[role="dialog"]')!.click();
    expect(fixture.componentInstance.fechamentos).toBe(0);

    elemento('[data-testid="visualizador-fundo"]')!.click();
    expect(fixture.componentInstance.fechamentos).toBe(1);
  });

  it('traz o foco de volta quando ele sai da janela', () => {
    abrir();

    elemento<HTMLButtonElement>('[data-testid="botao-fora"]')!.focus();

    expect(document.activeElement).toBe(elemento('[role="dialog"]'));
  });

  it('mostra o indicador de carregamento e a mensagem de erro', () => {
    fixture.componentInstance.carregando = true;
    abrir();
    expect(elemento('[role="dialog"]')!.textContent).toContain('Carregando documento...');

    fixture.componentInstance.carregando = false;
    fixture.componentInstance.erro = 'Falhou.';
    fixture.detectChanges();

    expect(elemento('[role="alert"]')!.textContent).toContain('Falhou.');
    expect(elemento('iframe')).toBeNull();
  });
});
