import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { CartaoPainelComponent } from './cartao-painel.component';

@Component({
  standalone: true,
  imports: [CartaoPainelComponent],
  template: `
    <app-cartao-painel
      titulo="Envios por mês"
      subtitulo="Últimos 12 meses"
      [carregando]="carregando"
      [vazio]="vazio"
      mensagemVazio="Nenhum envio no período."
    >
      @if (!carregando && !vazio) {
        <p data-testid="conteudo">gráfico</p>
      }
    </app-cartao-painel>
  `,
})
class HostComponent {
  carregando = false;
  vazio = false;
}

describe('CartaoPainelComponent', () => {
  let fixture: ComponentFixture<HostComponent>;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HostComponent] });
    fixture = TestBed.createComponent(HostComponent);
  });

  function existe(testId: string): boolean {
    return fixture.nativeElement.querySelector(`[data-testid="${testId}"]`) !== null;
  }

  it('mostra título, subtítulo e o conteúdo projetado', () => {
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('h2').textContent).toContain('Envios por mês');
    expect(fixture.nativeElement.textContent).toContain('Últimos 12 meses');
    expect(existe('conteudo')).toBeTrue();
    expect(existe('cartao-carregando')).toBeFalse();
    expect(existe('cartao-vazio')).toBeFalse();
  });

  it('mostra o esqueleto enquanto carrega', () => {
    fixture.componentInstance.carregando = true;
    fixture.detectChanges();

    expect(existe('cartao-carregando')).toBeTrue();
    expect(existe('conteudo')).toBeFalse();
    expect(fixture.nativeElement.querySelector('section').getAttribute('aria-busy')).toBe('true');
  });

  it('mostra a mensagem de estado vazio', () => {
    fixture.componentInstance.vazio = true;
    fixture.detectChanges();

    expect(existe('cartao-vazio')).toBeTrue();
    expect(fixture.nativeElement.querySelector('[data-testid="cartao-vazio"]').textContent).toContain('Nenhum envio no período.');
    expect(existe('conteudo')).toBeFalse();
  });
});
