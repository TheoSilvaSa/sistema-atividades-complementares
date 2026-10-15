import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';

import { DashboardService } from '../../../core/services/dashboard.service';
import { ExtratoService, FormatoExtrato } from '../../../core/services/extrato.service';
import { DashboardAlunoResponse } from '../../../core/models/dto';

@Component({
  selector: 'app-dashboard-aluno',
  standalone: true,
  imports: [DecimalPipe],
  template: `
    <div class="mb-6 flex flex-wrap items-start justify-between gap-3">
      <div>
        <h1 class="mb-1 text-xl font-semibold text-slate-800">Meu Progresso</h1>
        <p class="text-sm text-slate-500">Acompanhe suas horas de atividades complementares validadas.</p>
      </div>
      <div class="flex gap-2">
        <button
          type="button"
          data-testid="baixar-meu-extrato"
          class="rounded-lg border border-blue-600 px-4 py-2 text-sm font-medium text-blue-600 transition-colors hover:bg-blue-50 disabled:cursor-wait disabled:opacity-60"
          [disabled]="baixandoExtrato() !== null"
          (click)="baixarMeuExtrato('pdf')"
        >
          {{ baixandoExtrato() === 'pdf' ? 'Gerando…' : 'Extrato PDF' }}
        </button>
        <button
          type="button"
          data-testid="baixar-meu-extrato-csv"
          class="rounded-lg border border-blue-600 px-4 py-2 text-sm font-medium text-blue-600 transition-colors hover:bg-blue-50 disabled:cursor-wait disabled:opacity-60"
          [disabled]="baixandoExtrato() !== null"
          (click)="baixarMeuExtrato('csv')"
        >
          {{ baixandoExtrato() === 'csv' ? 'Gerando…' : 'Extrato CSV' }}
        </button>
      </div>
    </div>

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
              <div data-testid="distribuicao-categoria">
                <div class="mb-1 flex items-baseline justify-between text-xs text-slate-600">
                  <span>{{ item.categoriaNome }}</span>
                  @if (item.tetoHoras === null) {
                    <span>{{ item.horasAproveitadas | number: '1.0-0' }}h · sem limite</span>
                  } @else {
                    <span>{{ item.horasAproveitadas | number: '1.0-0' }}h de {{ item.tetoHoras }}h</span>
                  }
                </div>
                @if (item.tetoHoras !== null) {
                  <div class="h-2.5 w-full overflow-hidden rounded-full bg-slate-100">
                    <div
                      class="h-full rounded-full bg-emerald-500"
                      [style.width.%]="larguraProporcionalAoTeto(item.horasAproveitadas, item.tetoHoras)"
                    ></div>
                  </div>
                }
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
  protected readonly baixandoExtrato = signal<FormatoExtrato | null>(null);

  protected readonly percentualLimitado = computed(() => {
    const d = this.dashboard();
    if (!d) {
      return 0;
    }
    return Math.min(100, Math.max(0, d.percentualConcluido));
  });

  private readonly dashboardService = inject(DashboardService);
  private readonly extratoService = inject(ExtratoService);

  ngOnInit(): void {
    this.dashboardService.dashboardAluno().subscribe({
      next: (dashboard) => {
        this.dashboard.set(dashboard);
        this.carregando.set(false);
      },
      error: () => this.carregando.set(false),
    });
  }

  baixarMeuExtrato(formato: FormatoExtrato): void {
    this.baixandoExtrato.set(formato);
    const concluir = () => this.baixandoExtrato.set(null);
    const download = formato === 'pdf' ? this.extratoService.baixarMeuExtrato() : this.extratoService.baixarMeuExtratoCsv();
    download.subscribe({ complete: concluir, error: concluir });
  }

  protected larguraProporcionalAoTeto(horasAproveitadas: number, tetoHoras: number): number {
    if (!tetoHoras) {
      return 0;
    }
    return Math.min((horasAproveitadas / tetoHoras) * 100, 100);
  }
}
