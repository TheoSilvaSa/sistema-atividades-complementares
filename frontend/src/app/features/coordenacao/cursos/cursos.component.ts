import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { CursoService } from '../../../core/services/curso.service';
import { NotificationService } from '../../../core/services/notification.service';
import { CursoRequest, CursoResponse } from '../../../core/models/dto';

interface FormularioCurso {
  id: number | null;
  nome: string;
  cargaHorariaComplementarExigida: number | null;
}

const FORMULARIO_VAZIO: FormularioCurso = { id: null, nome: '', cargaHorariaComplementarExigida: null };

@Component({
  selector: 'app-cursos',
  standalone: true,
  imports: [FormsModule],
  template: `
    <h1 class="mb-1 text-xl font-semibold text-slate-800">Cursos</h1>
    <p class="mb-6 text-sm text-slate-500">
      Configure, por curso, a meta de horas de Atividades Complementares exigida para colação de grau (ex.: 100h).
    </p>

    <div class="mb-6 rounded-2xl bg-white p-5 shadow-sm">
      <h2 class="mb-3 text-sm font-semibold text-slate-700">{{ formulario.id ? 'Editar curso' : 'Novo curso' }}</h2>
      <div class="grid grid-cols-1 gap-3 md:grid-cols-3">
        <input
          class="rounded-lg border border-slate-300 px-3 py-2 text-sm md:col-span-2"
          placeholder="Nome do curso"
          [(ngModel)]="formulario.nome"
        />
        <div>
          <input
            class="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            type="number"
            min="1"
            placeholder="Horas Complementares Exigidas (h)"
            [(ngModel)]="formulario.cargaHorariaComplementarExigida"
          />
          <p class="mt-1 text-xs text-slate-400">Meta de Atividades Complementares para colação de grau, não a carga horária total do curso.</p>
        </div>
      </div>
      <div class="mt-3 flex gap-2">
        <button
          type="button"
          class="rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700 disabled:cursor-not-allowed disabled:opacity-60"
          [disabled]="salvando()"
          (click)="salvar()"
        >
          {{ formulario.id ? 'Salvar alterações' : 'Criar curso' }}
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
            <th class="px-4 py-3">Horas Complementares Exigidas</th>
            <th class="px-4 py-3"></th>
          </tr>
        </thead>
        <tbody class="divide-y divide-slate-100">
          @for (curso of cursos(); track curso.id) {
            <tr>
              <td class="px-4 py-3 font-medium text-slate-800">{{ curso.nome }}</td>
              <td class="px-4 py-3 text-slate-600">{{ curso.cargaHorariaComplementarExigida }}h</td>
              <td class="px-4 py-3 text-right">
                <button type="button" class="text-blue-600 hover:underline" (click)="editar(curso)">Editar</button>
              </td>
            </tr>
          }
        </tbody>
      </table>
    </div>
  `,
})
export class CursosComponent implements OnInit {
  protected readonly cursos = signal<CursoResponse[]>([]);
  protected readonly salvando = signal(false);
  protected formulario: FormularioCurso = { ...FORMULARIO_VAZIO };

  private readonly cursoService = inject(CursoService);
  private readonly notification = inject(NotificationService);

  ngOnInit(): void {
    this.carregar();
  }

  carregar(): void {
    this.cursoService.listar().subscribe((cursos) => this.cursos.set(cursos));
  }

  editar(curso: CursoResponse): void {
    this.formulario = {
      id: curso.id,
      nome: curso.nome,
      cargaHorariaComplementarExigida: curso.cargaHorariaComplementarExigida,
    };
  }

  limparFormulario(): void {
    this.formulario = { ...FORMULARIO_VAZIO };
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
        this.limparFormulario();
        this.carregar();
      },
      error: () => this.salvando.set(false),
    });
  }
}
