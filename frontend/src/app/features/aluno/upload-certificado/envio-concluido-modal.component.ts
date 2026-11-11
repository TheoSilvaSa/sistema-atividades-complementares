import { Component, ElementRef, EventEmitter, HostListener, Output, ViewChild } from '@angular/core';

export const MENSAGEM_ENVIO_CONCLUIDO =
  'Certificado enviado com sucesso! Ele será analisado e você pode acompanhar o status no histórico.';

/**
 * Resultado do envio: fecha só pelos botões ou pelo Esc (que equivale a "Enviar outro certificado"), prende o foco e
 * alterna o Tab entre os dois botões. O foco ao fechar fica a cargo da tela de envio.
 */
@Component({
  selector: 'app-envio-concluido-modal',
  standalone: true,
  template: `
    <div
      data-testid="envio-concluido"
      class="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-sm"
      (mousedown)="$event.preventDefault()"
    >
      <div
        #dialogo
        role="dialog"
        aria-modal="true"
        aria-labelledby="envio-concluido-titulo"
        aria-describedby="envio-concluido-mensagem"
        class="flex w-full max-w-md flex-col items-center gap-3 rounded-2xl bg-white p-6 text-center shadow-xl"
        (keydown)="aoTeclar($event)"
      >
        <div class="flex h-12 w-12 items-center justify-center rounded-full bg-emerald-100 text-emerald-600" aria-hidden="true">
          <svg class="h-6 w-6" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2.5">
            <path stroke-linecap="round" stroke-linejoin="round" d="M5 13l4 4L19 7" />
          </svg>
        </div>
        <h2 id="envio-concluido-titulo" class="text-base font-semibold text-slate-800">Certificado enviado</h2>
        <p id="envio-concluido-mensagem" class="text-sm text-slate-600">{{ mensagem }}</p>

        <div class="mt-3 flex w-full flex-col gap-2 sm:flex-row-reverse">
          <button
            #botaoEnviarOutro
            type="button"
            data-testid="botao-enviar-outro"
            class="w-full rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-blue-700 sm:flex-1"
            (click)="enviarOutro.emit()"
          >
            Enviar outro certificado
          </button>
          <button
            #botaoHistorico
            type="button"
            data-testid="botao-ver-historico"
            class="w-full rounded-lg border border-slate-300 px-4 py-2 text-sm font-medium text-slate-700 transition-colors hover:bg-slate-50 sm:flex-1"
            (click)="verHistorico.emit()"
          >
            Ver histórico
          </button>
        </div>
      </div>
    </div>
  `,
})
export class EnvioConcluidoModalComponent {
  @Output() readonly enviarOutro = new EventEmitter<void>();
  @Output() readonly verHistorico = new EventEmitter<void>();

  protected readonly mensagem = MENSAGEM_ENVIO_CONCLUIDO;

  @ViewChild('dialogo') private dialogoRef?: ElementRef<HTMLElement>;
  @ViewChild('botaoHistorico') private botaoHistoricoRef?: ElementRef<HTMLButtonElement>;

  private botaoEnviarOutro: HTMLButtonElement | null = null;

  @ViewChild('botaoEnviarOutro')
  set botaoPrincipal(ref: ElementRef<HTMLButtonElement> | undefined) {
    const elemento = ref?.nativeElement ?? null;
    if (elemento !== this.botaoEnviarOutro) {
      this.botaoEnviarOutro = elemento;
      elemento?.focus();
    }
  }

  @HostListener('document:keydown.escape', ['$event'])
  protected aoPressionarEscape(event: Event): void {
    event.preventDefault();
    this.enviarOutro.emit();
  }

  @HostListener('document:focusin', ['$event'])
  protected aoReceberFoco(event: FocusEvent): void {
    const dialogo = this.dialogoRef?.nativeElement;
    if (dialogo && !dialogo.contains(event.target as Node)) {
      this.botaoEnviarOutro?.focus();
    }
  }

  protected aoTeclar(event: KeyboardEvent): void {
    if (event.key !== 'Tab') {
      return;
    }
    event.preventDefault();
    const historico = this.botaoHistoricoRef?.nativeElement;
    const destino = document.activeElement === this.botaoEnviarOutro ? historico : this.botaoEnviarOutro;
    destino?.focus();
  }
}
