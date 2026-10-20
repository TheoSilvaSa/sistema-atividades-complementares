import { Component, ElementRef, HostListener, Input, ViewChild } from '@angular/core';

@Component({
  selector: 'app-overlay-carregamento',
  standalone: true,
  template: `
    @if (aberto) {
      <div
        data-testid="overlay-carregamento"
        class="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-sm"
        (mousedown)="$event.preventDefault()"
      >
        <div
          #dialogo
          role="dialog"
          aria-modal="true"
          aria-busy="true"
          aria-labelledby="overlay-carregamento-mensagem"
          tabindex="-1"
          class="flex w-full max-w-sm flex-col items-center gap-4 rounded-2xl bg-white p-6 text-center shadow-xl outline-none"
          (keydown)="onKeydown($event)"
        >
          <div class="h-10 w-10 animate-spin rounded-full border-4 border-blue-100 border-t-blue-600" aria-hidden="true"></div>
          <p id="overlay-carregamento-mensagem" class="text-sm font-medium text-slate-700" aria-live="polite">
            {{ mensagem }}
          </p>
        </div>
      </div>
    }
  `,
})
export class OverlayCarregamentoComponent {
  @Input() aberto = false;
  @Input() mensagem = '';

  private elementoDialogo: HTMLElement | null = null;
  private focoAnterior: HTMLElement | null = null;

  @ViewChild('dialogo')
  set dialogo(ref: ElementRef<HTMLElement> | undefined) {
    const elemento = ref?.nativeElement ?? null;
    if (elemento === this.elementoDialogo) {
      return;
    }
    if (elemento) {
      this.focoAnterior = document.activeElement instanceof HTMLElement ? document.activeElement : null;
      elemento.focus();
    } else if (this.focoAnterior?.isConnected) {
      this.focoAnterior.focus();
      this.focoAnterior = null;
    }
    this.elementoDialogo = elemento;
  }

  @HostListener('document:focusin', ['$event'])
  onFocusIn(event: FocusEvent): void {
    if (this.elementoDialogo && !this.elementoDialogo.contains(event.target as Node)) {
      this.elementoDialogo.focus();
    }
  }

  onKeydown(event: KeyboardEvent): void {
    if (event.key === 'Tab') {
      event.preventDefault();
    }
  }
}
