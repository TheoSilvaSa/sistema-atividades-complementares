import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { CategoriaService } from '../../../core/services/categoria.service';
import { NotificationService } from '../../../core/services/notification.service';
import { CategoriaRequest, CategoriaResponse } from '../../../core/models/dto';

interface FormularioCategoria {
  id: number | null;
  nome: string;
  tetoHoras: number | null;
  percentualAproveitamento: number | null;
}

const FORMULARIO_VAZIO: FormularioCategoria = { id: null, nome: '', tetoHoras: null, percentualAproveitamento: null };

@Component({
  selector: 'app-categorias',
  standalone: true,
  imports: [FormsModule],
  template: `
    <h1 class="mb-1 text-xl font-semibold text-slate-800">Categorias de Atividade</h1>
    <p class="mb-6 text-sm text-slate-500">Configure o teto de horas e o percentual de aproveitamento de cada categoria.</p>

    <div class="mb-6 rounded-2xl bg-white p-5 shadow-sm">
      <h2 class="mb-3 text-sm font-semibold text-slate-700">{{ formulario.id ? 'Editar categoria' : 'Nova categoria' }}</h2>
      <div class="grid grid-cols-1 gap-3 md:grid-cols-4">
        <input
          class="rounded-lg border border-slate-300 px-3 py-2 text-sm md:col-span-2"
          placeholder="Nome da categoria"
          [(ngModel)]="formulario.nome"
        />
        <input
          class="rounded-lg border border-slate-300 px-3 py-2 text-sm"
          type="number"
          min="1"
          placeholder="Teto de horas"
          [(ngModel)]="formulario.tetoHoras"
        />
        <input
          class="rounded-lg border border-slate-300 px-3 py-2 text-sm"
          type="number"
          min="0"
          max="100"
          placeholder="% de aproveitamento"
          [(ngModel)]="formulario.percentualAproveitamento"
        />
      </div>
      <div class="mt-3 flex gap-2">
        <button
          type="button"
          class="rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700 disabled:cursor-not-allowed disabled:opacity-60"
          [disabled]="salvando()"
          (click)="salvar()"
        >
          {{ formulario.id ? 'Salvar alterações' : 'Criar categoria' }}
        </button>
        @if (formulario.id) {
          <button type="button" class="rounded-lg border border-slate-300 px-4 py-2 text-sm text-slate-600" (click)="limparFormulario()">
            Cancelar edição
          </button>
        }
      </div>
    </div>

    <div class="overflow-hidden rounded-2xl bg-white shadow-sm">
      <table class="w-full text-sm">
        <thead class="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
          <tr>
            <th class="px-4 py-3">Nome</th>
            <th class="px-4 py-3">Teto</th>
            <th class="px-4 py-3">% Aproveitamento</th>
            <th class="px-4 py-3">Status</th>
            <th class="px-4 py-3"></th>
          </tr>
        </thead>
        <tbody class="divide-y divide-slate-100">
          @for (categoria of categorias(); track categoria.id) {
            <tr>
              <td class="px-4 py-3 font-medium text-slate-800">{{ categoria.nome }}</td>
              <td class="px-4 py-3 text-slate-600">{{ categoria.tetoHoras }}h</td>
              <td class="px-4 py-3 text-slate-600">{{ categoria.percentualAproveitamento }}%</td>
              <td class="px-4 py-3">
                <span
                  class="rounded-full px-3 py-1 text-xs font-semibold"
                  [class]="categoria.ativa ? 'bg-emerald-100 text-emerald-700' : 'bg-slate-100 text-slate-500'"
                >
                  {{ categoria.ativa ? 'Ativa' : 'Inativa' }}
                </span>
              </td>
              <td class="flex justify-end gap-3 px-4 py-3 text-right">
                <button type="button" class="text-blue-600 hover:underline" (click)="editar(categoria)">Editar</button>
                <button type="button" class="text-slate-500 hover:underline" (click)="alternarAtiva(categoria)">
                  {{ categoria.ativa ? 'Desativar' : 'Ativar' }}
                </button>
              </td>
            </tr>
          }
        </tbody>
      </table>
    </div>
  `,
})
export class CategoriasComponent implements OnInit {
  protected readonly categorias = signal<CategoriaResponse[]>([]);
  protected readonly salvando = signal(false);
  protected formulario: FormularioCategoria = { ...FORMULARIO_VAZIO };

  private readonly categoriaService = inject(CategoriaService);
  private readonly notification = inject(NotificationService);

  ngOnInit(): void {
    this.carregar();
  }

  carregar(): void {
    this.categoriaService.listar().subscribe((categorias) => this.categorias.set(categorias));
  }

  editar(categoria: CategoriaResponse): void {
    this.formulario = {
      id: categoria.id,
      nome: categoria.nome,
      tetoHoras: categoria.tetoHoras,
      percentualAproveitamento: categoria.percentualAproveitamento,
    };
  }

  limparFormulario(): void {
    this.formulario = { ...FORMULARIO_VAZIO };
  }

  salvar(): void {
    if (!this.formulario.nome || !this.formulario.tetoHoras || this.formulario.percentualAproveitamento === null) {
      this.notification.erro('Preencha todos os campos da categoria.');
      return;
    }

    const request: CategoriaRequest = {
      nome: this.formulario.nome,
      tetoHoras: this.formulario.tetoHoras,
      percentualAproveitamento: this.formulario.percentualAproveitamento,
    };

    this.salvando.set(true);
    const operacao = this.formulario.id
      ? this.categoriaService.atualizar(this.formulario.id, request)
      : this.categoriaService.criar(request);

    operacao.subscribe({
      next: () => {
        this.salvando.set(false);
        this.notification.sucesso('Categoria salva com sucesso.');
        this.limparFormulario();
        this.carregar();
      },
      error: () => this.salvando.set(false),
    });
  }

  alternarAtiva(categoria: CategoriaResponse): void {
    this.categoriaService.alterarStatusAtiva(categoria.id, !categoria.ativa).subscribe(() => {
      this.notification.sucesso(`Categoria ${!categoria.ativa ? 'ativada' : 'desativada'} com sucesso.`);
      this.carregar();
    });
  }
}
