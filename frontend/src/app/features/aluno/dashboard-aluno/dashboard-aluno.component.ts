import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';

import { DashboardService } from '../../../core/services/dashboard.service';
import { DashboardAlunoResponse } from '../../../core/models/dto';

@Component({
  selector: 'app-dashboard-aluno',
  standalone: true,
  imports: [DecimalPipe],
  template: `
    <h1 class="mb-1 text-xl font-semibold text-slate-800">Meu Progresso</h1>
    <p class="mb-6 text-sm text-slate-500">Acompanhe suas horas de atividades complementares validadas.</p>

    @if (dashboard(); as d) {
      <div class="rounded-2xl bg-white p-6 shadow-sm">
        <div class="mb-2 flex items-baseline justify-between">
          <span class="text-sm font-medium text-slate-700">Horas validadas</span>
          <span class="text-sm text-slate-500"
            >{{ d.totalHorasAproveitadas | number: '1.0-0' }}h de {{ d.cargaHorariaComplementarExigida }}h exigidas</span
          >
        </div>
        <div class="h-4 w-full overflow-hidden rounded-full bg-slate-100">
          <div
            class="h-full rounded-full bg-blue-600 transition-all"
            [style.width.%]="percentualLimitado()"
          ></div>
        </div>
        <p class="mt-2 text-right text-xs font-semibold text-blue-700">{{ d.percentualConcluido | number: '1.0-0' }}% concluído</p>
      </div>

      <div class="mt-6 rounded-2xl bg-white p-6 shadow-sm">
        <h2 class="mb-4 text-sm font-semibold text-slate-700">Distribuição por categoria</h2>

        @if (d.distribuicaoPorCategoria.length === 0) {
          <p class="text-sm text-slate-500">Nenhuma hora aprovada ainda.</p>
        } @else {
          <div class="flex flex-col gap-3">
            @for (item of d.distribuicaoPorCategoria; track item.categoriaNome) {
              <div>
                <div class="mb-1 flex items-baseline justify-between text-xs text-slate-600">
                  <span>{{ item.categoriaNome }}</span>
                  <span>{{ item.horasAproveitadas | number: '1.0-0' }}h de {{ item.tetoHoras }}h</span>
                </div>
                <div class="h-2.5 w-full overflow-hidden rounded-full bg-slate-100">
                  <div
                    class="h-full rounded-full bg-emerald-500"
                    [style.width.%]="larguraProporcionalAoTeto(item.horasAproveitadas, item.tetoHoras)"
                  ></div>
                </div>
              </div>
            }
          </div>
        }
      </div>
    } @else if (carregando()) {
      <p class="text-sm text-slate-500">Carregando...</p>
    }
  `,
})
export class DashboardAlunoComponent implements OnInit {
  protected readonly dashboard = signal<DashboardAlunoResponse | null>(null);
  protected readonly carregando = signal(true);

  protected readonly percentualLimitado = computed(() => {
    const d = this.dashboard();
    if (!d) {
      return 0;
    }
    return Math.min(100, Math.max(0, d.percentualConcluido));
  });

  private readonly dashboardService = inject(DashboardService);

  ngOnInit(): void {
    this.dashboardService.dashboardAluno().subscribe({
      next: (dashboard) => {
        this.dashboard.set(dashboard);
        this.carregando.set(false);
      },
      error: () => this.carregando.set(false),
    });
  }

  protected larguraProporcionalAoTeto(horasAproveitadas: number, tetoHoras: number): number {
    if (!tetoHoras) {
      return 0;
    }
    return Math.min((horasAproveitadas / tetoHoras) * 100, 100);
  }
}
