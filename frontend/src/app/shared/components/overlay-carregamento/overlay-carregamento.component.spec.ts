import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { OverlayCarregamentoComponent } from './overlay-carregamento.component';

@Component({
  standalone: true,
  imports: [OverlayCarregamentoComponent],
  template: `
    <button type="button" data-testid="botao-fora">Fora</button>
    <app-overlay-carregamento [aberto]="aberto" [mensagem]="mensagem" />
  `,
})
class HostComponent {
  aberto = false;
  mensagem = 'Carregando...';
}

describe('OverlayCarregamentoComponent', () => {
  let fixture: ComponentFixture<HostComponent>;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HostComponent] });
    fixture = TestBed.createComponent(HostComponent);
    document.body.appendChild(fixture.nativeElement);
  });

  afterEach(() => fixture.nativeElement.remove());

  function dialogo(): HTMLElement | null {
    return fixture.nativeElement.querySelector('[role="dialog"]');
  }

  function botaoFora(): HTMLButtonElement {
    return fixture.nativeElement.querySelector('[data-testid="botao-fora"]');
  }

  function abrir(): void {
    fixture.componentInstance.aberto = true;
    fixture.detectChanges();
  }

  it('não renderiza nada quando fechado', () => {
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[data-testid="overlay-carregamento"]')).toBeNull();
  });

  it('renderiza o diálogo acessível com a mensagem quando aberto', () => {
    abrir();

    const elemento = dialogo()!;
    expect(elemento.getAttribute('aria-modal')).toBe('true');
    expect(elemento.getAttribute('aria-busy')).toBe('true');
    expect(elemento.textContent).toContain('Carregando...');
  });

  it('atualiza a mensagem enquanto aberto', () => {
    abrir();
    fixture.componentInstance.mensagem = 'Analisando...';
    fixture.detectChanges();

    expect(dialogo()!.textContent).toContain('Analisando...');
  });

  it('recebe o foco ao abrir e o devolve ao fechar', () => {
    fixture.detectChanges();
    botaoFora().focus();

    abrir();
    expect(document.activeElement).toBe(dialogo());

    fixture.componentInstance.aberto = false;
    fixture.detectChanges();
    expect(document.activeElement).toBe(botaoFora());
  });

  it('mantém o foco no diálogo', () => {
    abrir();

    const tab = new KeyboardEvent('keydown', { key: 'Tab', cancelable: true });
    dialogo()!.dispatchEvent(tab);
    expect(tab.defaultPrevented).toBeTrue();

    botaoFora().focus();
    expect(document.activeElement).toBe(dialogo());
  });
});
