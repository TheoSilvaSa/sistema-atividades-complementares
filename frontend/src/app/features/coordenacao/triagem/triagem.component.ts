import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';

import { CategoriaService } from '../../../core/services/categoria.service';
import { TriagemService } from '../../../core/services/triagem.service';
import { CategoriaResponse, TriagemItemResponse } from '../../../core/models/dto';
import { StatusProtocolo } from '../../../core/models/enums';
import { Page } from '../../../core/models/page';
import { motivoRevisaoLabel, statusBadgeClass, statusLabel } from '../../../shared/utils/status.util';

const TAMANHO_PAGINA = 10;

@Component({
  selector: 'app-triagem',
  standalone: true,
  imports: [DatePipe, FormsModule],
  template: `
    <h1 class="mb-1 text-xl font-semibold text-slate-800">Fila de Triagem</h1>
    <p class="mb-6 text-sm text-slate-500">Protocolos aguardando decisão da coordenação.</p>

    <div class="mb-4 flex flex-wrap items-center justify-between gap-3">
      <div class="flex gap-2">
        <button
          type="button"
          class="rounded-lg px-4 py-2 text-sm font-medium transition-colors"
          [class.bg-blue-600]="abaAtiva() === status.AGUARDANDO_AUDITORIA"
          [class.text-white]="abaAtiva() === status.AGUARDANDO_AUDITORIA"
          [class.bg-white]="abaAtiva() !== status.AGUARDANDO_AUDITORIA"
          [class.text-slate-600]="abaAtiva() !== status.AGUARDANDO_AUDITORIA"
          (click)="selecionarAba(status.AGUARDANDO_AUDITORIA)"
        >
          Fluxo Regular
        </button>
        <button
          type="button"
          class="rounded-lg px-4 py-2 text-sm font-medium transition-colors"
          [class.bg-orange-600]="abaAtiva() === status.REVISAO_NECESSARIA"
          [class.text-white]="abaAtiva() === status.REVISAO_NECESSARIA"
          [class.bg-white]="abaAtiva() !== status.REVISAO_NECESSARIA"
          [class.text-slate-600]="abaAtiva() !== status.REVISAO_NECESSARIA"
          (click)="selecionarAba(status.REVISAO_NECESSARIA)"
        >
          Exceções
        </button>
      </div>

      <select
        class="rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500"
        [(ngModel)]="categoriaFiltro"
        (ngModelChange)="carregar()"
      >
        <option [ngValue]="undefined">Todas as categorias</option>
        @for (categoria of categorias(); track categoria.id) {
          <option [ngValue]="categoria.id">{{ categoria.nome }}</option>
        }
      </select>
    </div>

    @if (pagina(); as p) {
      @if (p.content.length === 0) {
        <div class="rounded-2xl bg-white p-8 text-center text-sm text-slate-500 shadow-sm">Nenhum protocolo nesta fila.</div>
      } @else {
      <div class="overflow-hidden rounded-2xl bg-white shadow-sm">
        <table class="w-full text-sm">
          <thead class="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
            <tr>
              <th class="px-4 py-3">Aluno</th>
              <th class="px-4 py-3">Categoria</th>
              <th class="px-4 py-3">Status</th>
              <th class="px-4 py-3">Enviado em</th>
              <th class="px-4 py-3"></th>
            </tr>
          </thead>
          <tbody class="divide-y divide-slate-100">
            @for (item of p.content; track item.protocoloId) {
              <tr class="cursor-pointer hover:bg-slate-50" (click)="abrir(item)">
                <td class="px-4 py-3">
                  <p class="font-medium text-slate-800">{{ item.alunoNome }}</p>
                  <p class="text-xs text-slate-500">{{ item.alunoMatricula }}</p>
                </td>
                <td class="px-4 py-3 text-slate-600">{{ item.categoriaNome }}</td>
                <td class="px-4 py-3">
                  <span class="rounded-full px-3 py-1 text-xs font-semibold" [class]="statusBadgeClass(item.status)">
                    {{ statusLabel(item.status) }}
                  </span>
                  @if (item.motivoRevisao) {
                    <p class="mt-1 text-xs text-orange-600">{{ motivoRevisaoLabel(item.motivoRevisao) }}</p>
                  }
                </td>
                <td class="px-4 py-3 text-slate-500">{{ item.dataEnvio | date: 'dd/MM/yyyy HH:mm' }}</td>
                <td class="px-4 py-3 text-right text-blue-600">Auditar →</td>
              </tr>
            }
          </tbody>
        </table>
      </div>

      <div class="mt-4 flex items-center justify-between text-sm text-slate-500">
        <span>Página {{ p.number + 1 }} de {{ p.totalPages || 1 }} · {{ p.totalElements }} protocolo(s)</span>
        <div class="flex gap-2">
          <button
            type="button"
            class="rounded-lg border border-slate-300 px-3 py-1.5 disabled:cursor-not-allowed disabled:opacity-50"
            [disabled]="p.first"
            (click)="mudarPagina(p.number - 1)"
          >
            Anterior
          </button>
          <button
            type="button"
            class="rounded-lg border border-slate-300 px-3 py-1.5 disabled:cursor-not-allowed disabled:opacity-50"
            [disabled]="p.last"
            (click)="mudarPagina(p.number + 1)"
          >
            Próxima
          </button>
        </div>
      </div>
      }
    } @else if (carregando()) {
      <p class="text-sm text-slate-500">Carregando...</p>
    }
  `,
})
export class TriagemComponent implements OnInit {
  protected readonly status = StatusProtocolo;
  protected readonly abaAtiva = signal<StatusProtocolo>(StatusProtocolo.AGUARDANDO_AUDITORIA);
  protected readonly pagina = signal<Page<TriagemItemResponse> | null>(null);
  protected readonly categorias = signal<CategoriaResponse[]>([]);
  protected readonly carregando = signal(true);
  protected categoriaFiltro: number | undefined;
  private paginaAtual = 0;

  protected readonly statusLabel = statusLabel;
  protected readonly statusBadgeClass = statusBadgeClass;
  protected readonly motivoRevisaoLabel = motivoRevisaoLabel;

  private readonly triagemService = inject(TriagemService);
  private readonly categoriaService = inject(CategoriaService);
  private readonly router = inject(Router);

  ngOnInit(): void {
    this.categoriaService.listar().subscribe((categorias) => this.categorias.set(categorias));
    this.carregar();
  }

  selecionarAba(status: StatusProtocolo): void {
    this.abaAtiva.set(status);
    this.paginaAtual = 0;
    this.carregar();
  }

  mudarPagina(pagina: number): void {
    this.paginaAtual = pagina;
    this.carregar();
  }

  carregar(): void {
    this.carregando.set(true);
    this.triagemService
      .listarTriagem(this.abaAtiva(), this.paginaAtual, TAMANHO_PAGINA, this.categoriaFiltro)
      .subscribe({
        next: (pagina) => {
          this.pagina.set(pagina);
          this.carregando.set(false);
        },
        error: () => this.carregando.set(false),
      });
  }

  abrir(item: TriagemItemResponse): void {
    this.router.navigate(['/coordenacao/protocolos', item.protocoloId]);
  }
}
