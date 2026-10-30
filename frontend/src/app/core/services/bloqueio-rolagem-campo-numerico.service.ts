import { DOCUMENT } from '@angular/common';
import { DestroyRef, Injectable, NgZone, inject } from '@angular/core';

/**
 * Impede que a rolagem do mouse altere o valor de um campo numérico focado (comportamento do
 * Chrome), sem travar a rolagem da página: o campo perde o foco antes de o navegador aplicar o
 * passo. O listener é passivo e as setas do teclado continuam funcionando.
 */
@Injectable({ providedIn: 'root' })
export class BloqueioRolagemCampoNumericoService {
  constructor() {
    const documento = inject(DOCUMENT);
    const aoRolar = (evento: WheelEvent): void => {
      const alvo = evento.target;
      if (alvo instanceof HTMLInputElement && alvo.type === 'number' && alvo === documento.activeElement) {
        alvo.blur();
      }
    };

    inject(NgZone).runOutsideAngular(() => documento.addEventListener('wheel', aoRolar, { passive: true }));
    inject(DestroyRef).onDestroy(() => documento.removeEventListener('wheel', aoRolar));
  }
}
