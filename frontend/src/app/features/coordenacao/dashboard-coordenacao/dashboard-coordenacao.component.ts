import { Component, OnInit, inject, signal } from '@angular/core';

import { DashboardService } from '../../../core/services/dashboard.service';
import { DashboardCoordenadorResponse } from '../../../core/models/dto';

interface CardMetrico {
  label: string;
  valor: number;
  cor: string;
}

@Component({
  selector: 'app-dashboard-coordenacao',
  standalone: true,
  template: `
    <h1 class="mb-1 text-xl font-semibold text-slate-800">Dashboard da Coordenação</h1>
    <p class="mb-6 text-sm text-slate-500">Visão geral da fila de protocolos e dos discentes.</p>

    @if (cards().length > 0) {
      <div class="grid grid-cols-2 gap-4 md:grid-cols-4">
        @for (card of cards(); track card.label) {
          <div class="rounded-2xl bg-white p-5 shadow-sm">
            <p class="text-xs font-medium uppercase tracking-wide text-slate-500">{{ card.label }}</p>
            <p class="mt-2 text-3xl font-semibold" [class]="card.cor">{{ card.valor }}</p>
          </div>
        }
      </div>

      @if (dashboard(); as d) {
        <div class="mt-6 rounded-2xl bg-white p-6 shadow-sm">
          <h2 class="mb-4 text-sm font-semibold text-slate-700">Situação dos discentes</h2>
          <div class="flex items-center gap-6">
            <div class="flex-1">
              <div class="mb-1 flex justify-between text-xs text-slate-600">
                <span>Aptos a colar grau</span>
                <span>{{ d.totalAlunosAptos }} / {{ d.totalAlunosAptos + d.totalAlunosPendentes }}</span>
              </div>
              <div class="h-3 w-full overflow-hidden rounded-full bg-slate-100">
                <div class="h-full rounded-full bg-emerald-500" [style.width.%]="percentualAptos()"></div>
              </div>
            </div>
          </div>
        </div>
      }
    } @else if (carregando()) {
      <p class="text-sm text-slate-500">Carregando...</p>
    }
  `,
})
export class DashboardCoordenacaoComponent implements OnInit {
  protected readonly dashboard = signal<DashboardCoordenadorResponse | null>(null);
  protected readonly carregando = signal(true);
  protected readonly cards = signal<CardMetrico[]>([]);

  private readonly dashboardService = inject(DashboardService);

  ngOnInit(): void {
    this.dashboardService.dashboardCoordenador().subscribe({
      next: (d) => {
        this.dashboard.set(d);
        this.cards.set([
          { label: 'Pendentes', valor: d.totalPendentes, cor: 'text-amber-600' },
          { label: 'Em Análise', valor: d.totalEmAnalise, cor: 'text-orange-600' },
          { label: 'Aprovados', valor: d.totalAprovados, cor: 'text-emerald-600' },
          { label: 'Rejeitados', valor: d.totalRejeitados, cor: 'text-red-600' },
        ]);
        this.carregando.set(false);
      },
      error: () => this.carregando.set(false),
    });
  }

  protected percentualAptos(): number {
    const d = this.dashboard();
    if (!d) {
      return 0;
    }
    const total = d.totalAlunosAptos + d.totalAlunosPendentes;
    return total === 0 ? 0 : Math.round((d.totalAlunosAptos / total) * 100);
  }
}
