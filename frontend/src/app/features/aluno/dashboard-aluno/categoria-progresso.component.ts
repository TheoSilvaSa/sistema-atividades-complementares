import { Component, Input } from '@angular/core';
import { DecimalPipe } from '@angular/common';

import { CategoriaProgressoResponse } from '../../../core/models/dto';

@Component({
  selector: 'app-categoria-progresso',
  standalone: true,
  imports: [DecimalPipe],
  template: `
    <div data-testid="categoria-progresso" [class.opacity-60]="zerada">
      <div class="mb-1 flex flex-wrap items-baseline justify-between gap-x-3 gap-y-1 text-xs">
        <span [class]="zerada ? 'text-slate-500' : 'font-medium text-slate-700'">
          {{ categoria.nome }}
          @if (categoria.limiteComprovantes === 1) {
            <span class="font-normal text-slate-400">(1 comprovante)</span>
          }
          @if (!categoria.ativa) {
            <span class="font-normal text-slate-400">· inativa</span>
          }
        </span>
        <span class="flex items-center gap-2 text-slate-600">
          @if (categoria.emAnalise > 0) {
            <span data-testid="em-analise" class="rounded-full bg-slate-100 px-2 py-0.5 font-medium text-slate-600"
              >{{ categoria.emAnalise }} em análise</span
            >
          }
          @if (categoria.tetoHoras === null) {
            <span>{{ categoria.horasAproveitadas | number: '1.0-0' }}h · sem limite</span>
          } @else if (categoria.limiteAtingido) {
            <span>{{ categoria.horasAproveitadas | number: '1.0-0' }}h de {{ categoria.tetoHoras }}h</span>
            <span data-testid="limite-completo" class="rounded-full bg-emerald-100 px-2 py-0.5 font-semibold text-emerald-700"
              >Completo</span
            >
          } @else {
            <span
              >{{ categoria.horasAproveitadas | number: '1.0-0' }}h de {{ categoria.tetoHoras }}h · restam
              {{ categoria.horasRestantes | number: '1.0-0' }}h</span
            >
          }
        </span>
      </div>
      @if (categoria.tetoHoras !== null) {
        <div class="h-2 w-full overflow-hidden rounded-full bg-slate-100">
          <div data-testid="barra-categoria" class="h-full rounded-full bg-emerald-500" [style.width.%]="largura"></div>
        </div>
      }
    </div>
  `,
})
export class CategoriaProgressoComponent {
  @Input({ required: true }) categoria!: CategoriaProgressoResponse;

  protected get zerada(): boolean {
    return this.categoria.horasAproveitadas === 0 && this.categoria.emAnalise === 0;
  }

  protected get largura(): number {
    const { horasAproveitadas, tetoHoras, limiteAtingido } = this.categoria;
    if (limiteAtingido) {
      return 100;
    }
    if (!tetoHoras) {
      return 0;
    }
    return Math.min((horasAproveitadas / tetoHoras) * 100, 100);
  }
}
