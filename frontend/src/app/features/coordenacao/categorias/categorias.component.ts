import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { CategoriaService } from '../../../core/services/categoria.service';
import { NotificationService } from '../../../core/services/notification.service';
import { CategoriaRequest, CategoriaResponse } from '../../../core/models/dto';
import { EixoAcademico, ModoCalculoCategoria } from '../../../core/models/enums';
import { ApenasInteirosDirective } from '../../../shared/directives/apenas-inteiros.directive';
import { eixoLabel } from '../../../shared/utils/eixo.util';
import { normalizarTexto } from '../../../shared/utils/texto.util';

interface FormularioCategoria {
  id: number | null;
  nome: string;
  tetoHoras: number | null;
  semLimite: boolean;
  eixoAcademico: EixoAcademico | null;
  modoCalculo: ModoCalculoCategoria;
  percentualAproveitamento: number | null;
  horasFixasPorComprovante: number | null;
  horasMinimasComprovante: number | null;
  horasMaximasComprovante: number | null;
}

type StatusFiltro = 'TODAS' | 'ATIVAS' | 'INATIVAS';

const FORMULARIO_VAZIO: FormularioCategoria = {
  id: null,
  nome: '',
  tetoHoras: null,
  semLimite: false,
  eixoAcademico: null,
  modoCalculo: ModoCalculoCategoria.PERCENTUAL,
  percentualAproveitamento: null,
  horasFixasPorComprovante: null,
  horasMinimasComprovante: null,
  horasMaximasComprovante: null,
};


const MODO_LABELS: Record<ModoCalculoCategoria, string> = {
  [ModoCalculoCategoria.PERCENTUAL]: 'Percentual sobre a carga do comprovante',
  [ModoCalculoCategoria.HORAS_FIXAS]: 'Horas fixas por comprovante',
};

@Component({
  selector: 'app-categorias',
  standalone: true,
  imports: [FormsModule, ApenasInteirosDirective],
  template: `
    <div class="mb-1 flex items-center justify-between">
      <h1 class="text-xl font-semibold text-slate-800">Categorias de Atividade</h1>
      <button
        type="button"
        class="rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700"
        (click)="abrirNovo()"
      >
        + Nova Categoria
      </button>
    </div>
    <p class="mb-6 text-sm text-slate-500">
      Tabela de Atividades Complementares (Ensino, Pesquisa e Extensão) — piso e teto do comprovante, modo de cálculo e teto por categoria.
    </p>

    <div class="mb-4 flex flex-wrap items-center gap-3">
      <input
        type="text"
        class="min-w-[220px] flex-1 rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500"
        placeholder="Buscar por nome..."
        [(ngModel)]="termoBusca"
      />
      <select
        class="rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500"
        [(ngModel)]="eixoFiltro"
      >
        <option [ngValue]="null">Todos os eixos</option>
        @for (eixo of eixos; track eixo) {
          <option [ngValue]="eixo">{{ eixoLabel(eixo) }}</option>
        }
      </select>
      <select
        class="rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500"
        [(ngModel)]="statusFiltro"
      >
        <option value="TODAS">Todos os status</option>
        <option value="ATIVAS">Ativas</option>
        <option value="INATIVAS">Inativas</option>
      </select>
    </div>

    <div class="overflow-hidden rounded-2xl bg-white shadow-sm">
      <table class="w-full text-sm">
        <thead class="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
          <tr>
            <th class="px-4 py-3">Nome</th>
            <th class="px-4 py-3">Eixo</th>
            <th class="px-4 py-3">Cálculo</th>
            <th class="px-4 py-3">Teto</th>
            <th class="px-4 py-3">Status</th>
            <th class="px-4 py-3"></th>
          </tr>
        </thead>
        <tbody class="divide-y divide-slate-100">
          @for (categoria of listaFiltrada(); track categoria.id) {
            <tr>
              <td class="px-4 py-3 font-medium text-slate-800">{{ categoria.nome }}</td>
              <td class="px-4 py-3 text-slate-600">{{ eixoLabel(categoria.eixoAcademico) }}</td>
              <td class="px-4 py-3 text-slate-600">
                @if (categoria.modoCalculo === modoPercentual) {
                  {{ categoria.percentualAproveitamento }}%
                } @else {
                  {{ categoria.horasFixasPorComprovante }}h fixas
                }
              </td>
              <td class="px-4 py-3 text-slate-600">{{ categoria.tetoHoras === null ? 'Sem limite' : categoria.tetoHoras + 'h' }}</td>
              <td class="px-4 py-3">
                <span
                  class="rounded-full px-3 py-1 text-xs font-semibold"
                  [class]="categoria.ativa ? 'bg-emerald-100 text-emerald-700' : 'bg-slate-100 text-slate-500'"
                >
                  {{ categoria.ativa ? 'Ativa' : 'Inativa' }}
                </span>
              </td>
              <td class="flex justify-end gap-3 px-4 py-3 text-right">
                <button type="button" class="text-blue-600 hover:underline" (click)="abrirEdicao(categoria)">Editar</button>
                <button type="button" class="text-slate-500 hover:underline" (click)="alternarAtiva(categoria)">
                  {{ categoria.ativa ? 'Desativar' : 'Ativar' }}
                </button>
              </td>
            </tr>
          } @empty {
            <tr>
              <td class="px-4 py-8 text-center text-sm text-slate-500" colspan="6">Nenhuma categoria encontrada com esses filtros.</td>
            </tr>
          }
        </tbody>
      </table>
    </div>

    @if (modalAberto()) {
      <div class="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4" (click)="fecharModal()">
        <div class="max-h-[90vh] w-full max-w-2xl overflow-y-auto rounded-2xl bg-white p-6 shadow-xl" (click)="$event.stopPropagation()">
          <h2 class="mb-4 text-base font-semibold text-slate-800">
            {{ categoriaEmEdicaoNome ? 'Editar Categoria: ' + categoriaEmEdicaoNome : 'Nova Categoria' }}
          </h2>

          <div class="grid grid-cols-1 gap-3 md:grid-cols-2">
            <input
              class="rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500 md:col-span-2"
              placeholder="Nome da categoria"
              [(ngModel)]="formulario.nome"
            />
            <select class="self-start rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500" [(ngModel)]="formulario.eixoAcademico">
              <option [ngValue]="null" disabled>Eixo acadêmico</option>
              @for (eixo of eixos; track eixo) {
                <option [ngValue]="eixo">{{ eixoLabel(eixo) }}</option>
              }
            </select>
            <div class="flex flex-col gap-1">
              <input
                class="rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500 disabled:cursor-not-allowed disabled:bg-slate-50"
                type="number"
                min="1"
                appApenasInteiros
                data-testid="teto-horas"
                [placeholder]="formulario.semLimite ? 'Sem limite na categoria' : 'Teto da categoria (h)'"
                [disabled]="formulario.semLimite"
                [(ngModel)]="formulario.tetoHoras"
              />
              <label class="flex items-center gap-2 text-xs text-slate-600">
                <input
                  type="checkbox"
                  data-testid="sem-limite"
                  [(ngModel)]="formulario.semLimite"
                  (ngModelChange)="alternarSemLimite($event)"
                />
                Sem limite na categoria
              </label>
            </div>

            <select class="rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500" [(ngModel)]="formulario.modoCalculo">
              @for (modo of modos; track modo) {
                <option [ngValue]="modo">{{ modoLabel(modo) }}</option>
              }
            </select>

            @if (formulario.modoCalculo === modoPercentual) {
              <input
                class="rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500"
                type="number"
                min="0"
                max="100"
                placeholder="% de aproveitamento"
                [(ngModel)]="formulario.percentualAproveitamento"
              />
            } @else {
              <input
                class="rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500"
                type="number"
                min="0"
                appApenasInteiros
                placeholder="Horas fixas por comprovante"
                [(ngModel)]="formulario.horasFixasPorComprovante"
              />
            }

            <input
              class="rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500"
              type="number"
              min="0"
              appApenasInteiros
              placeholder="Mín. horas do comprovante (opcional)"
              [(ngModel)]="formulario.horasMinimasComprovante"
            />
            <input
              class="rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500"
              type="number"
              min="0"
              appApenasInteiros
              placeholder="Máx. horas do comprovante (opcional)"
              [(ngModel)]="formulario.horasMaximasComprovante"
            />
          </div>

          <div class="mt-5 flex justify-end gap-2">
            <button type="button" class="rounded-lg border border-slate-300 px-4 py-2 text-sm text-slate-600" (click)="fecharModal()">
              Cancelar
            </button>
            <button
              type="button"
              class="rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700 disabled:cursor-not-allowed disabled:opacity-60"
              [disabled]="salvando()"
              (click)="salvar()"
            >
              {{ categoriaEmEdicaoNome ? 'Salvar Alterações' : 'Criar categoria' }}
            </button>
          </div>
        </div>
      </div>
    }
  `,
})
export class CategoriasComponent implements OnInit {
  protected readonly categorias = signal<CategoriaResponse[]>([]);
  protected readonly salvando = signal(false);
  protected readonly modalAberto = signal(false);
  protected formulario: FormularioCategoria = { ...FORMULARIO_VAZIO };
  protected categoriaEmEdicaoNome: string | null = null;

  protected termoBusca = '';
  protected eixoFiltro: EixoAcademico | null = null;
  protected statusFiltro: StatusFiltro = 'TODAS';

  protected readonly eixos = Object.values(EixoAcademico);
  protected readonly eixoLabel = eixoLabel;
  protected readonly modos = Object.values(ModoCalculoCategoria);
  protected readonly modoPercentual = ModoCalculoCategoria.PERCENTUAL;

  private readonly categoriaService = inject(CategoriaService);
  private readonly notification = inject(NotificationService);

  ngOnInit(): void {
    this.carregar();
  }

  carregar(): void {
    this.categoriaService.listar().subscribe((categorias) => this.categorias.set(categorias));
  }

  protected listaFiltrada(): CategoriaResponse[] {
    const termo = normalizarTexto(this.termoBusca.trim());
    return this.categorias().filter((categoria) => {
      const nomeCorresponde = !termo || normalizarTexto(categoria.nome).includes(termo);
      const eixoCorresponde = !this.eixoFiltro || categoria.eixoAcademico === this.eixoFiltro;
      const statusCorresponde =
        this.statusFiltro === 'TODAS' ||
        (this.statusFiltro === 'ATIVAS' && categoria.ativa) ||
        (this.statusFiltro === 'INATIVAS' && !categoria.ativa);
      return nomeCorresponde && eixoCorresponde && statusCorresponde;
    });
  }

  abrirNovo(): void {
    this.formulario = { ...FORMULARIO_VAZIO };
    this.categoriaEmEdicaoNome = null;
    this.modalAberto.set(true);
  }

  abrirEdicao(categoria: CategoriaResponse): void {
    this.formulario = {
      id: categoria.id,
      nome: categoria.nome,
      tetoHoras: categoria.tetoHoras,
      semLimite: categoria.tetoHoras === null,
      eixoAcademico: categoria.eixoAcademico,
      modoCalculo: categoria.modoCalculo,
      percentualAproveitamento: categoria.percentualAproveitamento,
      horasFixasPorComprovante: categoria.horasFixasPorComprovante,
      horasMinimasComprovante: categoria.horasMinimasComprovante,
      horasMaximasComprovante: categoria.horasMaximasComprovante,
    };
    this.categoriaEmEdicaoNome = categoria.nome;
    this.modalAberto.set(true);
  }

  fecharModal(): void {
    this.modalAberto.set(false);
    this.formulario = { ...FORMULARIO_VAZIO };
    this.categoriaEmEdicaoNome = null;
  }

  salvar(): void {
    if (!this.formulario.nome || !this.formulario.eixoAcademico) {
      this.notification.erro('Preencha nome e eixo acadêmico.');
      return;
    }
    if (!this.formulario.semLimite && !this.formulario.tetoHoras) {
      this.notification.erro('Informe o teto da categoria ou marque "Sem limite na categoria".');
      return;
    }
    if (this.formulario.modoCalculo === ModoCalculoCategoria.PERCENTUAL && this.formulario.percentualAproveitamento === null) {
      this.notification.erro('Informe o percentual de aproveitamento.');
      return;
    }
    if (this.formulario.modoCalculo === ModoCalculoCategoria.HORAS_FIXAS && this.formulario.horasFixasPorComprovante === null) {
      this.notification.erro('Informe as horas fixas por comprovante.');
      return;
    }

    const request: CategoriaRequest = {
      nome: this.formulario.nome,
      tetoHoras: this.formulario.semLimite ? null : this.formulario.tetoHoras,
      eixoAcademico: this.formulario.eixoAcademico,
      modoCalculo: this.formulario.modoCalculo,
      percentualAproveitamento: this.formulario.modoCalculo === ModoCalculoCategoria.PERCENTUAL
        ? this.formulario.percentualAproveitamento
        : null,
      horasFixasPorComprovante: this.formulario.modoCalculo === ModoCalculoCategoria.HORAS_FIXAS
        ? this.formulario.horasFixasPorComprovante
        : null,
      horasMinimasComprovante: this.formulario.horasMinimasComprovante,
      horasMaximasComprovante: this.formulario.horasMaximasComprovante,
    };

    this.salvando.set(true);
    const operacao = this.formulario.id
      ? this.categoriaService.atualizar(this.formulario.id, request)
      : this.categoriaService.criar(request);

    operacao.subscribe({
      next: () => {
        this.salvando.set(false);
        this.notification.sucesso('Categoria salva com sucesso.');
        this.fecharModal();
        this.carregar();
      },
      error: () => this.salvando.set(false),
    });
  }

  protected alternarSemLimite(semLimite: boolean): void {
    if (semLimite) {
      this.formulario.tetoHoras = null;
    }
  }

  alternarAtiva(categoria: CategoriaResponse): void {
    this.categoriaService.alterarStatusAtiva(categoria.id, !categoria.ativa).subscribe(() => {
      this.notification.sucesso(`Categoria ${!categoria.ativa ? 'ativada' : 'desativada'} com sucesso.`);
      this.carregar();
    });
  }

  protected modoLabel(modo: ModoCalculoCategoria): string {
    return MODO_LABELS[modo] ?? modo;
  }
}
