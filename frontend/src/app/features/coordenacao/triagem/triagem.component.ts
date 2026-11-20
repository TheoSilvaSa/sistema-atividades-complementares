import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Params, Router } from '@angular/router';
import { Subject, Subscription, debounceTime, map } from 'rxjs';

import { CategoriaService } from '../../../core/services/categoria.service';
import { TriagemService } from '../../../core/services/triagem.service';
import { CategoriaResponse, TriagemItemResponse } from '../../../core/models/dto';
import { StatusProtocolo } from '../../../core/models/enums';
import { Page } from '../../../core/models/page';
import { motivoRevisaoLabel, statusBadgeClass, statusLabel } from '../../../shared/utils/status.util';
import {
  AbaTriagem,
  ESTADO_INICIAL_TRIAGEM,
  EstadoTriagem,
  TAMANHO_MAXIMO_BUSCA,
  lerEstadoTriagem,
  mesmosParametros,
  normalizarBusca,
  parametrosDoEstadoTriagem,
} from './estado-triagem';

const TAMANHO_PAGINA = 10;

const STATUS_POR_ABA: Record<AbaTriagem, StatusProtocolo[]> = {
  REGULAR: [StatusProtocolo.AGUARDANDO_AUDITORIA],
  EXCECOES: [StatusProtocolo.REVISAO_NECESSARIA],
  HISTORICO: [StatusProtocolo.APROVADO, StatusProtocolo.REJEITADO],
};

@Component({
  selector: 'app-triagem',
  standalone: true,
  imports: [DatePipe, DecimalPipe, FormsModule],
  template: `
    <h1 class="mb-1 text-xl font-semibold text-slate-800">Fila de Triagem</h1>
    <p class="mb-6 text-sm text-slate-500">Protocolos aguardando decisão da coordenação.</p>

    <div class="mb-4 flex flex-wrap items-center justify-between gap-3">
      <div class="flex gap-2">
        <button
          type="button"
          class="rounded-lg px-4 py-2 text-sm font-medium transition-colors"
          [class.bg-blue-600]="abaAtiva() === 'REGULAR'"
          [class.text-white]="abaAtiva() === 'REGULAR'"
          [class.bg-white]="abaAtiva() !== 'REGULAR'"
          [class.text-slate-600]="abaAtiva() !== 'REGULAR'"
          (click)="selecionarAba('REGULAR')"
        >
          Fluxo Regular
        </button>
        <button
          type="button"
          class="rounded-lg px-4 py-2 text-sm font-medium transition-colors"
          [class.bg-orange-600]="abaAtiva() === 'EXCECOES'"
          [class.text-white]="abaAtiva() === 'EXCECOES'"
          [class.bg-white]="abaAtiva() !== 'EXCECOES'"
          [class.text-slate-600]="abaAtiva() !== 'EXCECOES'"
          (click)="selecionarAba('EXCECOES')"
        >
          Exceções
        </button>
        <button
          type="button"
          class="rounded-lg px-4 py-2 text-sm font-medium transition-colors"
          [class.bg-slate-700]="abaAtiva() === 'HISTORICO'"
          [class.text-white]="abaAtiva() === 'HISTORICO'"
          [class.bg-white]="abaAtiva() !== 'HISTORICO'"
          [class.text-slate-600]="abaAtiva() !== 'HISTORICO'"
          (click)="selecionarAba('HISTORICO')"
        >
          Histórico
        </button>
      </div>

      <div class="flex gap-2">
        <input
          type="text"
          placeholder="Buscar por nome ou matrícula do aluno"
          class="w-64 rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500"
          [maxlength]="tamanhoMaximoBusca"
          [(ngModel)]="nomeFiltro"
          (ngModelChange)="aoDigitarBusca($event)"
        />

        <select
          class="rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500"
          [(ngModel)]="categoriaFiltro"
          (ngModelChange)="aoMudarCategoria($event)"
        >
          <option [ngValue]="undefined">Todas as categorias</option>
          @for (categoria of categorias(); track categoria.id) {
            <option [ngValue]="categoria.id">{{ categoria.nome }}</option>
          }
        </select>
      </div>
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
              @if (abaAtiva() === 'HISTORICO') {
                <th class="px-4 py-3">Horas aproveitadas</th>
                <th class="px-4 py-3">Decidido em</th>
              } @else {
                <th class="px-4 py-3">Enviado em</th>
              }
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
                  @if (abaAtiva() === 'HISTORICO' && item.justificativaDecisao) {
                    <p class="mt-1 max-w-xs text-xs text-slate-500">{{ item.justificativaDecisao }}</p>
                  }
                </td>
                @if (abaAtiva() === 'HISTORICO') {
                  <td class="px-4 py-3 text-slate-600">
                    {{ item.cargaHorariaAproveitada !== null ? (item.cargaHorariaAproveitada | number: '1.0-0') + 'h' : '—' }}
                  </td>
                  <td class="px-4 py-3 text-slate-500">{{ item.dataAtualizacao | date: 'dd/MM/yyyy HH:mm' }}</td>
                } @else {
                  <td class="px-4 py-3 text-slate-500">{{ item.dataEnvio | date: 'dd/MM/yyyy HH:mm' }}</td>
                }
                <td class="px-4 py-3 text-right text-blue-600">{{ abaAtiva() === 'HISTORICO' ? 'Ver detalhes →' : 'Auditar →' }}</td>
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
export class TriagemComponent implements OnInit, OnDestroy {
  protected readonly abaAtiva = signal<AbaTriagem>('REGULAR');
  protected readonly pagina = signal<Page<TriagemItemResponse> | null>(null);
  protected readonly categorias = signal<CategoriaResponse[]>([]);
  protected readonly carregando = signal(true);
  protected categoriaFiltro: number | undefined;
  protected nomeFiltro = '';
  protected readonly tamanhoMaximoBusca = TAMANHO_MAXIMO_BUSCA;

  protected readonly statusLabel = statusLabel;
  protected readonly statusBadgeClass = statusBadgeClass;
  protected readonly motivoRevisaoLabel = motivoRevisaoLabel;

  private readonly triagemService = inject(TriagemService);
  private readonly categoriaService = inject(CategoriaService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  /** Último estado lido da URL, que é a fonte da aba, da página, da busca e da categoria. */
  private estado: EstadoTriagem = ESTADO_INICIAL_TRIAGEM;
  private categoriasCarregadas = false;
  private carregamento: Subscription | null = null;
  private urlSubscription: Subscription | null = null;

  /** Evita disparar uma requisição a cada tecla digitada: aguarda uma pausa na digitação e
   * ignora o termo igual ao atual (ex.: só um espaço a mais nas pontas). */
  private readonly buscaSubject = new Subject<string>();
  private readonly buscaSubscription: Subscription = this.buscaSubject
    .pipe(map(normalizarBusca), debounceTime(300))
    .subscribe((busca) => {
      if (busca !== this.estado.busca) {
        this.navegar({ ...this.estado, busca, pagina: 0 });
      }
    });

  ngOnInit(): void {
    this.categoriaService.listarAtivas().subscribe((categorias) => {
      this.categorias.set(categorias);
      this.categoriasCarregadas = true;
      if (!this.categoriaValida(this.estado.categoria)) {
        this.navegar({ ...this.estado, categoria: undefined, pagina: 0 });
      }
    });
    this.urlSubscription = this.route.queryParams.subscribe((params) => this.aoMudarUrl(params));
  }

  ngOnDestroy(): void {
    this.buscaSubscription.unsubscribe();
    this.urlSubscription?.unsubscribe();
    this.carregamento?.unsubscribe();
  }

  selecionarAba(aba: AbaTriagem): void {
    this.navegar({ ...this.estado, aba, pagina: 0 });
  }

  mudarPagina(pagina: number): void {
    this.navegar({ ...this.estado, pagina });
  }

  /** O termo buscado persiste ao trocar de aba/categoria, permitindo inspecionar o fluxo
   * regular, as exceções e o histórico do mesmo aluno sem redigitar a busca. */
  aoDigitarBusca(termo: string): void {
    this.buscaSubject.next(termo);
  }

  aoMudarCategoria(categoria: number | undefined): void {
    this.navegar({ ...this.estado, categoria, pagina: 0 });
  }

  abrir(item: TriagemItemResponse): void {
    this.router.navigate(['/coordenacao/protocolos', item.protocoloId], {
      queryParams: parametrosDoEstadoTriagem(this.estado),
    });
  }

  /** Corrige a URL com valores inválidos, repetidos, desconhecidos ou padrão; com a URL já normalizada, carrega a fila. */
  private aoMudarUrl(params: Params): void {
    const lido = lerEstadoTriagem(params);
    const estado = this.categoriaValida(lido.categoria) ? lido : { ...lido, categoria: undefined, pagina: 0 };
    if (!mesmosParametros(params, parametrosDoEstadoTriagem(estado))) {
      this.navegar(estado);
      return;
    }
    this.aplicar(estado);
    this.carregar();
  }

  /** Clicar de novo na aba atual não muda a URL, e o roteador ignoraria a navegação; nesse caso, só recarrega. */
  private navegar(estado: EstadoTriagem): void {
    const queryParams = parametrosDoEstadoTriagem(estado);
    if (mesmosParametros(this.route.snapshot.queryParams, queryParams)) {
      this.aplicar(estado);
      this.carregar();
      return;
    }
    this.router.navigate([], { relativeTo: this.route, queryParams, replaceUrl: true });
  }

  private aplicar(estado: EstadoTriagem): void {
    this.estado = estado;
    this.abaAtiva.set(estado.aba);
    this.categoriaFiltro = estado.categoria;
    if (normalizarBusca(this.nomeFiltro) !== estado.busca) {
      this.nomeFiltro = estado.busca;
    }
  }

  private categoriaValida(categoria: number | undefined): boolean {
    return categoria === undefined || !this.categoriasCarregadas || this.categorias().some((c) => c.id === categoria);
  }

  /** Página que deixou de existir (o último item foi decidido, ou a URL pediu uma página a mais) vai para a última que existe. */
  private carregar(): void {
    const estado = this.estado;
    this.carregamento?.unsubscribe();
    this.carregando.set(true);
    this.carregamento = this.triagemService
      .listarTriagem(STATUS_POR_ABA[estado.aba], estado.pagina, TAMANHO_PAGINA, estado.categoria, estado.busca)
      .subscribe({
        next: (pagina) => {
          if (pagina.content.length === 0 && pagina.number > 0) {
            this.navegar({ ...estado, pagina: Math.max(pagina.totalPages - 1, 0) });
            return;
          }
          this.pagina.set(pagina);
          this.carregando.set(false);
        },
        error: () => this.carregando.set(false),
      });
  }
}
