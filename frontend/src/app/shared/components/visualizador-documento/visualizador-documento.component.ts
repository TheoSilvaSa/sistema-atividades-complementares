import { Component, ElementRef, EventEmitter, HostListener, Input, Output, ViewChild } from '@angular/core';
import { SafeResourceUrl } from '@angular/platform-browser';

@Component({
  selector: 'app-visualizador-documento',
  standalone: true,
  template: `
    @if (aberto) {
      <div
        data-testid="visualizador-fundo"
        class="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/60 p-4"
        (click)="aoClicarNoFundo($event)"
      >
        <div
          #dialogo
          role="dialog"
          aria-modal="true"
          aria-labelledby="visualizador-documento-titulo"
          tabindex="-1"
          class="flex h-[90vh] w-[95vw] flex-col overflow-hidden rounded-2xl bg-white shadow-xl outline-none"
          (keydown.escape)="fechar.emit()"
        >
          <div class="flex items-center justify-between border-b border-slate-100 px-5 py-3">
            <h2 id="visualizador-documento-titulo" class="text-sm font-semibold text-slate-800">{{ titulo }}</h2>
            <button
              type="button"
              data-testid="visualizador-fechar"
              class="rounded-lg border border-slate-300 px-3 py-1.5 text-sm text-slate-600 hover:bg-slate-50"
              (click)="fechar.emit()"
            >
              Fechar
            </button>
          </div>

          <div class="flex-1 overflow-hidden bg-slate-50">
            @if (carregando) {
              <div class="flex h-full flex-col items-center justify-center gap-3" aria-live="polite">
                <div class="h-8 w-8 animate-spin rounded-full border-4 border-blue-100 border-t-blue-600" aria-hidden="true"></div>
                <p class="text-sm text-slate-500">Carregando documento...</p>
              </div>
            } @else if (erro) {
              <div class="flex h-full items-center justify-center p-6" role="alert">
                <p class="text-sm text-red-600">{{ erro }}</p>
              </div>
            } @else if (url) {
              <iframe [src]="url" class="h-full w-full" [title]="titulo"></iframe>
            }
          </div>
        </div>
      </div>
    }
  `,
})
export class VisualizadorDocumentoComponent {
  @Input() aberto = false;
  @Input() url: SafeResourceUrl | null = null;
  @Input() carregando = false;
  @Input() erro: string | null = null;
  @Input() titulo = 'Documento';
  @Output() readonly fechar = new EventEmitter<void>();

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

  aoClicarNoFundo(event: MouseEvent): void {
    if (event.target === event.currentTarget) {
      this.fechar.emit();
    }
  }
}
