import { TestBed } from '@angular/core/testing';

import { BloqueioRolagemCampoNumericoService } from './bloqueio-rolagem-campo-numerico.service';

describe('BloqueioRolagemCampoNumericoService', () => {
  let campos: HTMLInputElement[];

  function criarCampo(tipo: string): HTMLInputElement {
    const campo = document.createElement('input');
    campo.type = tipo;
    document.body.appendChild(campo);
    campos.push(campo);
    return campo;
  }

  function rolarSobre(campo: HTMLInputElement): WheelEvent {
    const evento = new WheelEvent('wheel', { bubbles: true, cancelable: true, deltaY: 100 });
    campo.dispatchEvent(evento);
    return evento;
  }

  beforeEach(() => {
    campos = [];
    TestBed.inject(BloqueioRolagemCampoNumericoService);
  });

  afterEach(() => campos.forEach((campo) => campo.remove()));

  it('tira o foco do campo numérico focado ao rolar o mouse sobre ele', () => {
    const campo = criarCampo('number');
    campo.focus();

    rolarSobre(campo);

    expect(document.activeElement).not.toBe(campo);
  });

  it('não interrompe a rolagem da página', () => {
    const campo = criarCampo('number');
    campo.focus();

    const evento = rolarSobre(campo);

    expect(evento.defaultPrevented).toBeFalse();
  });

  it('não mexe no foco de outro campo numérico ao rolar sobre um campo sem foco', () => {
    const focado = criarCampo('number');
    const outro = criarCampo('number');
    focado.focus();

    rolarSobre(outro);

    expect(document.activeElement).toBe(focado);
  });

  it('mantém o foco de um campo de texto ao rolar sobre ele', () => {
    const campo = criarCampo('text');
    campo.focus();

    rolarSobre(campo);

    expect(document.activeElement).toBe(campo);
  });

  it('deixa de agir depois de destruído', () => {
    TestBed.resetTestingModule();
    const campo = criarCampo('number');
    campo.focus();

    rolarSobre(campo);

    expect(document.activeElement).toBe(campo);
  });
});
