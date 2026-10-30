import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { CursoService } from '../../../core/services/curso.service';
import { NotificationService } from '../../../core/services/notification.service';
import { CursoRequest, CursoResponse } from '../../../core/models/dto';
import { ApenasInteirosDirective } from '../../../shared/directives/apenas-inteiros.directive';
import { normalizarTexto } from '../../../shared/utils/texto.util';

interface FormularioCurso {
  id: number | null;
  nome: string;
  cargaHorariaComplementarExigida: number | null;
}

const FORMULARIO_VAZIO: FormularioCurso = { id: null, nome: '', cargaHorariaComplementarExigida: null };

@Component({
  selector: 'app-cursos',
  standalone: true,
  imports: [FormsModule, ApenasInteirosDirective],
  template: `
    <div class="mb-1 flex items-center justify-between">
      <h1 class="text-xl font-semibold text-slate-800">Cursos</h1>
      <button
        type="button"
        class="rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700"
        (click)="abrirNovo()"
      >
        + Novo Curso
      </button>
    </div>
    <p class="mb-6 text-sm text-slate-500">
      Configure, por curso, a meta de horas de Atividades Complementares exigida para colação de grau (ex.: 100h).
    </p>

    <div class="mb-4 flex flex-wrap items-center gap-3">
      <input
        type="text"
        class="min-w-[220px] flex-1 rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500"
        placeholder="Buscar por nome..."
        [(ngModel)]="termoBusca"
      />
    </div>

    <div class="overflow-hidden rounded-2xl bg-white shadow-sm">
      <table class="w-full text-sm">
        <thead class="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
          <tr>
            <th class="px-4 py-3">Nome</th>
            <th class="px-4 py-3">Horas Complementares Exigidas</th>
            <th class="px-4 py-3"></th>
          </tr>
        </thead>
        <tbody class="divide-y divide-slate-100">
          @for (curso of listaFiltrada(); track curso.id) {
            <tr>
              <td class="px-4 py-3 font-medium text-slate-800">{{ curso.nome }}</td>
              <td class="px-4 py-3 text-slate-600">{{ curso.cargaHorariaComplementarExigida }}h</td>
              <td class="px-4 py-3 text-right">
                <button type="button" class="text-blue-600 hover:underline" (click)="abrirEdicao(curso)">Editar</button>
              </td>
            </tr>
          } @empty {
            <tr>
              <td class="px-4 py-8 text-center text-sm text-slate-500" colspan="3">Nenhum curso encontrado com esse filtro.</td>
            </tr>
          }
        </tbody>
      </table>
    </div>

    @if (modalAberto()) {
      <div class="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4" (click)="fecharModal()">
        <div class="w-full max-w-lg rounded-2xl bg-white p-6 shadow-xl" (click)="$event.stopPropagation()">
          <h2 class="mb-4 text-base font-semibold text-slate-800">
            {{ cursoEmEdicaoNome ? 'Editar Curso: ' + cursoEmEdicaoNome : 'Novo Curso' }}
          </h2>

          <div class="grid grid-cols-1 gap-3">
            <input
              class="rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500"
              placeholder="Nome do curso"
              [(ngModel)]="formulario.nome"
            />
            <div>
              <input
                class="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500"
                type="number"
                min="1"
                appApenasInteiros
                placeholder="Horas Complementares Exigidas (h)"
                [(ngModel)]="formulario.cargaHorariaComplementarExigida"
              />
              <p class="mt-1 text-xs text-slate-400">Meta de Atividades Complementares para colação de grau, não a carga horária total do curso.</p>
            </div>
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
              {{ cursoEmEdicaoNome ? 'Salvar Alterações' : 'Criar Curso' }}
            </button>
          </div>
        </div>
      </div>
    }
  `,
})
export class CursosComponent implements OnInit {
  protected readonly cursos = signal<CursoResponse[]>([]);
  protected readonly salvando = signal(false);
  protected readonly modalAberto = signal(false);
  protected formulario: FormularioCurso = { ...FORMULARIO_VAZIO };
  protected cursoEmEdicaoNome: string | null = null;

  protected termoBusca = '';

  private readonly cursoService = inject(CursoService);
  private readonly notification = inject(NotificationService);

  ngOnInit(): void {
    this.carregar();
  }

  carregar(): void {
    this.cursoService.listar().subscribe((cursos) => this.cursos.set(cursos));
  }

  protected listaFiltrada(): CursoResponse[] {
    const termo = normalizarTexto(this.termoBusca.trim());
    return this.cursos().filter((curso) => !termo || normalizarTexto(curso.nome).includes(termo));
  }

  abrirNovo(): void {
    this.formulario = { ...FORMULARIO_VAZIO };
    this.cursoEmEdicaoNome = null;
    this.modalAberto.set(true);
  }

  abrirEdicao(curso: CursoResponse): void {
    this.formulario = {
      id: curso.id,
      nome: curso.nome,
      cargaHorariaComplementarExigida: curso.cargaHorariaComplementarExigida,
    };
    this.cursoEmEdicaoNome = curso.nome;
    this.modalAberto.set(true);
  }

  fecharModal(): void {
    this.modalAberto.set(false);
    this.formulario = { ...FORMULARIO_VAZIO };
    this.cursoEmEdicaoNome = null;
  }

  salvar(): void {
    if (!this.formulario.nome || !this.formulario.cargaHorariaComplementarExigida) {
      this.notification.erro('Preencha todos os campos do curso.');
      return;
    }

    const request: CursoRequest = {
      nome: this.formulario.nome,
      cargaHorariaComplementarExigida: this.formulario.cargaHorariaComplementarExigida,
    };

    this.salvando.set(true);
    const operacao = this.formulario.id
      ? this.cursoService.atualizar(this.formulario.id, request)
      : this.cursoService.criar(request);

    operacao.subscribe({
      next: () => {
        this.salvando.set(false);
        this.notification.sucesso('Curso salvo com sucesso.');
        this.fecharModal();
        this.carregar();
      },
      error: () => this.salvando.set(false),
    });
  }
}
