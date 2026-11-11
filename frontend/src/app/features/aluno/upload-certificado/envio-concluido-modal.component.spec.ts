import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { EnvioConcluidoModalComponent, MENSAGEM_ENVIO_CONCLUIDO } from './envio-concluido-modal.component';

@Component({
  standalone: true,
  imports: [EnvioConcluidoModalComponent],
  template: `
    <button type="button" data-testid="fora">Fora</button>
    @if (aberto) {
      <app-envio-concluido-modal (enviarOutro)="enviarOutro = enviarOutro + 1" (verHistorico)="verHistorico = verHistorico + 1" />
    }
  `,
})
class HostComponent {
  aberto = true;
  enviarOutro = 0;
  verHistorico = 0;
}

describe('EnvioConcluidoModalComponent', () => {
  let fixture: ComponentFixture<HostComponent>;
  let host: HostComponent;

  beforeEach(() => {
    fixture = TestBed.createComponent(HostComponent);
    host = fixture.componentInstance;
    document.body.appendChild(fixture.nativeElement);
    fixture.detectChanges();
  });

  afterEach(() => fixture.nativeElement.remove());

  function elemento(testId: string): HTMLElement {
    return fixture.nativeElement.querySelector(`[data-testid="${testId}"]`);
  }

  function dialogo(): HTMLElement {
    return fixture.nativeElement.querySelector('[role="dialog"]');
  }

  function teclar(alvo: EventTarget, key: string, shiftKey = false): KeyboardEvent {
    const evento = new KeyboardEvent('keydown', { key, shiftKey, bubbles: true, cancelable: true });
    alvo.dispatchEvent(evento);
    fixture.detectChanges();
    return evento;
  }

  it('renderiza o diálogo acessível com a mensagem única de sucesso', () => {
    expect(dialogo().getAttribute('aria-modal')).toBe('true');
    expect(dialogo().getAttribute('aria-busy')).toBeNull();
    expect(document.getElementById(dialogo().getAttribute('aria-labelledby')!)!.textContent).toContain('Certificado enviado');
    expect(document.getElementById(dialogo().getAttribute('aria-describedby')!)!.textContent).toContain(MENSAGEM_ENVIO_CONCLUIDO);
  });

  it('não tem botão de fechar além das duas ações', () => {
    const botoes = Array.from(dialogo().querySelectorAll('button')).map((b) => b.textContent!.trim());
    expect(botoes).toEqual(['Enviar outro certificado', 'Ver histórico']);
  });

  it('dá o foco inicial a "Enviar outro certificado"', () => {
    expect(document.activeElement).toBe(elemento('botao-enviar-outro'));
  });

  it('emite cada ação pelo seu botão', () => {
    elemento('botao-enviar-outro').click();
    elemento('botao-ver-historico').click();

    expect(host.enviarOutro).toBe(1);
    expect(host.verHistorico).toBe(1);
  });

  it('Esc equivale a "Enviar outro certificado"', () => {
    const evento = teclar(document.activeElement!, 'Escape');

    expect(host.enviarOutro).toBe(1);
    expect(host.verHistorico).toBe(0);
    expect(evento.defaultPrevented).toBeTrue();
  });

  it('Tab e Shift+Tab alternam entre os dois botões', () => {
    teclar(document.activeElement!, 'Tab');
    expect(document.activeElement).toBe(elemento('botao-ver-historico'));

    teclar(document.activeElement!, 'Tab');
    expect(document.activeElement).toBe(elemento('botao-enviar-outro'));

    teclar(document.activeElement!, 'Tab', true);
    expect(document.activeElement).toBe(elemento('botao-ver-historico'));

    const evento = teclar(document.activeElement!, 'Tab', true);
    expect(document.activeElement).toBe(elemento('botao-enviar-outro'));
    expect(evento.defaultPrevented).toBeTrue();
  });

  it('clique no fundo não fecha nem emite ação', () => {
    const fundo = elemento('envio-concluido');
    const mousedown = new MouseEvent('mousedown', { bubbles: true, cancelable: true });
    fundo.dispatchEvent(mousedown);
    fundo.click();
    fixture.detectChanges();

    expect(mousedown.defaultPrevented).toBeTrue();
    expect(host.enviarOutro).toBe(0);
    expect(host.verHistorico).toBe(0);
    expect(dialogo()).not.toBeNull();
  });

  it('devolve o foco ao diálogo quando ele escapa', () => {
    elemento('fora').focus();

    expect(document.activeElement).toBe(elemento('botao-enviar-outro'));
  });

  it('deixa de reagir ao Esc depois de fechado', () => {
    host.aberto = false;
    fixture.detectChanges();

    teclar(document.body, 'Escape');

    expect(host.enviarOutro).toBe(0);
  });
});
