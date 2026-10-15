import { Component, Input } from '@angular/core';

@Component({
  selector: 'app-cartao-painel',
  standalone: true,
  template: `
    <section class="flex h-full flex-col rounded-2xl bg-white p-6 shadow-sm" [attr.aria-busy]="carregando">
      <h2 class="text-sm font-semibold text-slate-700">{{ titulo }}</h2>
      @if (subtitulo) {
        <p class="mt-0.5 text-xs text-slate-500">{{ subtitulo }}</p>
      }
      <div class="mt-4 flex-1">
        @if (carregando) {
          <div data-testid="cartao-carregando" class="h-56 animate-pulse rounded-xl bg-slate-100">
            <span class="sr-only">Carregando...</span>
          </div>
        } @else if (vazio) {
          <p data-testid="cartao-vazio" class="flex h-56 items-center justify-center rounded-xl bg-slate-50 px-4 text-center text-sm text-slate-500">
            {{ mensagemVazio }}
          </p>
        }
        <ng-content />
      </div>
    </section>
  `,
})
export class CartaoPainelComponent {
  @Input({ required: true }) titulo!: string;
  @Input() subtitulo = '';
  @Input() carregando = false;
  @Input() vazio = false;
  @Input() mensagemVazio = 'Ainda não há dados para exibir.';
}
