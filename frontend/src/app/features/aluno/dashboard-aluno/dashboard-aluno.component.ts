import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';

import { DashboardService } from '../../../core/services/dashboard.service';
import { ExtratoService, FormatoExtrato } from '../../../core/services/extrato.service';
import { CategoriaProgressoResponse, DashboardAlunoResponse } from '../../../core/models/dto';
import { EixoAcademico, SituacaoAluno } from '../../../core/models/enums';
import { EIXOS_ORDENADOS, eixoLabel } from '../../../shared/utils/eixo.util';
import { CategoriaProgressoComponent } from './categoria-progresso.component';

interface GrupoEixo {
  eixo: EixoAcademico;
  label: string;
  horas: number;
  categorias: CategoriaProgressoResponse[];
}

@Component({
  selector: 'app-dashboard-aluno',
  standalone: true,
  imports: [DecimalPipe, RouterLink, CategoriaProgressoComponent],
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
        @if (concluida()) {
          <div
            data-testid="carga-concluida"
            class="mb-4 flex items-center gap-2 rounded-xl bg-emerald-50 px-4 py-3 text-sm font-semibold text-emerald-700"
          >
            <svg class="h-5 w-5 flex-none" viewBox="0 0 20 20" fill="currentColor" aria-hidden="true">
              <path
                fill-rule="evenodd"
                d="M16.7 5.3a1 1 0 0 1 0 1.4l-8 8a1 1 0 0 1-1.4 0l-4-4a1 1 0 1 1 1.4-1.4L8 12.6l7.3-7.3a1 1 0 0 1 1.4 0Z"
                clip-rule="evenodd"
              />
            </svg>
            Carga horária concluída
          </div>
        }
        <div class="mb-2 flex items-baseline justify-between">
          <span class="text-sm font-medium text-slate-700">Horas validadas</span>
          <span class="text-sm text-slate-500"
            >{{ d.totalHorasAproveitadas | number: '1.0-0' }}h de {{ d.cargaHorariaComplementarExigida }}h exigidas</span
          >
        </div>
        <div class="h-4 w-full overflow-hidden rounded-full bg-slate-100">
          <div
            data-testid="barra-progresso-geral"
            class="h-full rounded-full transition-all"
            [class]="concluida() ? 'bg-emerald-500' : 'bg-blue-600'"
            [style.width.%]="percentualLimitado()"
          ></div>
        </div>
        <p class="mt-2 text-right text-xs font-semibold" [class]="concluida() ? 'text-emerald-700' : 'text-blue-700'">
          {{ d.percentualConcluido | number: '1.0-0' }}% concluído
        </p>
        @if (d.totalHorasAproveitadas === 0) {
          <p data-testid="sem-horas" class="mt-3 text-sm text-slate-500">
            Você ainda não tem horas validadas.
            <a routerLink="/aluno/upload" class="font-medium text-blue-600 hover:underline">Envie um certificado</a>.
          </p>
        }
      </div>

      <div class="mt-6 rounded-2xl bg-white p-6 shadow-sm">
        <h2 class="text-sm font-semibold text-slate-700">Horas por eixo</h2>
        <p class="mb-4 text-xs text-slate-500">Apenas informativo: os eixos não têm limite próprio.</p>
        <div class="grid grid-cols-1 gap-3 sm:grid-cols-3">
          @for (eixo of gruposPorEixo(); track eixo.eixo) {
            <div data-testid="resumo-eixo" class="rounded-xl bg-slate-50 px-4 py-3">
              <p class="text-xs font-medium uppercase tracking-wide text-slate-500">{{ eixo.label }}</p>
              <p class="mt-1 text-2xl font-semibold text-slate-800">{{ eixo.horas | number: '1.0-0' }}h</p>
            </div>
          }
        </div>
      </div>

      <div class="mt-6 rounded-2xl bg-white p-6 shadow-sm">
        <h2 class="mb-4 text-sm font-semibold text-slate-700">Progresso por categoria</h2>

        @if (d.categorias.length === 0) {
          <p class="text-sm text-slate-500">Nenhuma categoria disponível.</p>
        } @else {
          <div class="flex flex-col gap-6">
            @for (eixo of gruposPorEixo(); track eixo.eixo) {
              @if (eixo.categorias.length > 0) {
                <section data-testid="grupo-eixo">
                  <h3 class="mb-3 border-b border-slate-100 pb-1 text-xs font-semibold uppercase tracking-wide text-slate-500">
                    {{ eixo.label }}
                  </h3>
                  <div class="flex flex-col gap-3">
                    @for (categoria of eixo.categorias; track categoria.categoriaId) {
                      <app-categoria-progresso [categoria]="categoria" />
                    }
                  </div>
                </section>
              }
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

  protected readonly concluida = computed(() => this.dashboard()?.situacao === SituacaoAluno.APTO);

  protected readonly gruposPorEixo = computed<GrupoEixo[]>(() => {
    const d = this.dashboard();
    if (!d) {
      return [];
    }
    return EIXOS_ORDENADOS.map((eixo) => ({
      eixo,
      label: eixoLabel(eixo),
      horas: d.horasPorEixo.find((item) => item.eixo === eixo)?.horasAproveitadas ?? 0,
      categorias: d.categorias.filter((categoria) => categoria.eixo === eixo),
    }));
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
}
