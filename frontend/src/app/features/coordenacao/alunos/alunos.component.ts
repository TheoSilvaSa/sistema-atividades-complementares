import { DecimalPipe } from '@angular/common';
import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Subject, Subscription, debounceTime, distinctUntilChanged } from 'rxjs';

import { AlunoResumoResponse, StatusContaResponse } from '../../../core/models/dto';
import { SituacaoAluno } from '../../../core/models/enums';
import { Page } from '../../../core/models/page';
import { AlunosCoordenacaoService } from '../../../core/services/alunos-coordenacao.service';
import { ExtratoService, FormatoExtrato } from '../../../core/services/extrato.service';
import { AcaoMenu, MenuAcoesComponent } from '../../../shared/components/menu-acoes/menu-acoes.component';
import { CadastroAlunoModalComponent } from './cadastro-aluno-modal.component';
import { RedefinirSenhaModalComponent } from './redefinir-senha-modal.component';
import { StatusContaModalComponent } from './status-conta-modal.component';

export const TAMANHO_PAGINA_ALUNOS = 10;

const ACAO_REDEFINIR_SENHA = 'redefinir-senha';
const ACAO_INATIVAR_CONTA = 'inativar-conta';
const ACAO_REATIVAR_CONTA = 'reativar-conta';
/** Conta inativa não oferece "Redefinir senha": o back-end recusa (422), porque a senha não serviria para entrar. */
const ACOES_CONTA_ATIVA: readonly AcaoMenu[] = [
  { id: ACAO_REDEFINIR_SENHA, label: 'Redefinir senha' },
  { id: ACAO_INATIVAR_CONTA, label: 'Inativar conta' },
];
const ACOES_CONTA_INATIVA: readonly AcaoMenu[] = [{ id: ACAO_REATIVAR_CONTA, label: 'Reativar conta' }];

@Component({
  selector: 'app-alunos',
  standalone: true,
  imports: [
    CadastroAlunoModalComponent,
    DecimalPipe,
    FormsModule,
    MenuAcoesComponent,
    RedefinirSenhaModalComponent,
    StatusContaModalComponent,
  ],
  template: `
    <h1 class="mb-1 text-xl font-semibold text-slate-800">Alunos</h1>
    <p class="mb-6 text-sm text-slate-500">Acompanhamento da carga horária complementar e emissão do extrato individual.</p>

    <div class="mb-4 flex flex-wrap items-center justify-end gap-2">
      <input
        type="text"
        data-testid="busca"
        placeholder="Buscar por nome ou matrícula"
        class="w-64 rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500"
        [(ngModel)]="termoBusca"
        (ngModelChange)="aoDigitarBusca($event)"
      />
      <select
        data-testid="filtro-situacao"
        class="rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500"
        [(ngModel)]="situacaoFiltro"
        (ngModelChange)="aoMudarFiltro()"
      >
        <option [ngValue]="undefined">Todas as situações</option>
        <option [ngValue]="SituacaoAluno.APTO">Aptos</option>
        <option [ngValue]="SituacaoAluno.PENDENTE">Pendentes</option>
      </select>
      <button
        type="button"
        data-testid="novo-aluno"
        class="rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-blue-700"
        (click)="cadastroAberto.set(true)"
      >
        Novo aluno
      </button>
    </div>

    @if (cadastroAberto()) {
      <app-cadastro-aluno-modal (fechar)="aoFecharCadastro($event)" />
    }

    @if (alunoRedefinicao(); as aluno) {
      <app-redefinir-senha-modal [aluno]="aluno" (fechar)="alunoRedefinicao.set(null)" />
    }

    @if (alunoStatusConta(); as aluno) {
      <app-status-conta-modal [aluno]="aluno" (fechar)="aoFecharStatusConta($event)" />
    }

    @if (pagina(); as p) {
      @if (p.content.length === 0) {
        <div class="rounded-2xl bg-white p-8 text-center text-sm text-slate-500 shadow-sm">Nenhum aluno encontrado.</div>
      } @else {
        <div class="overflow-hidden rounded-2xl bg-white shadow-sm">
          <table class="w-full text-sm">
            <thead class="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
              <tr>
                <th class="px-4 py-3">Aluno</th>
                <th class="px-4 py-3">Curso</th>
                <th class="px-4 py-3">Horas aprovadas</th>
                <th class="px-4 py-3">Situação</th>
                <th class="px-4 py-3"></th>
              </tr>
            </thead>
            <tbody class="divide-y divide-slate-100">
              @for (aluno of p.content; track aluno.id) {
                <tr data-testid="linha-aluno">
                  <td class="px-4 py-3">
                    <p class="font-medium text-slate-800">
                      {{ aluno.nome }}
                      @if (!aluno.ativo) {
                        <span
                          data-testid="badge-inativa"
                          class="ml-2 rounded-full bg-slate-200 px-2 py-0.5 text-xs font-semibold text-slate-600"
                        >
                          Inativa
                        </span>
                      }
                    </p>
                    <p class="text-xs text-slate-500">{{ aluno.matricula ?? '—' }}</p>
                  </td>
                  <td class="px-4 py-3 text-slate-600">
                    @if (aluno.cursoNome) {
                      {{ aluno.cursoNome }}
                    } @else {
                      <span class="italic text-slate-400">Sem curso vinculado</span>
                    }
                  </td>
                  <td class="px-4 py-3">
                    <p data-testid="horas" class="text-slate-700">
                      {{ aluno.horasAprovadas | number: '1.0-0' }} / {{ aluno.cargaHorariaExigida ?? '—' }} h
                    </p>
                    <div class="mt-1 h-1.5 w-32 overflow-hidden rounded-full bg-slate-100">
                      <div class="h-full rounded-full bg-blue-600" [style.width.%]="percentual(aluno)"></div>
                    </div>
                  </td>
                  <td class="px-4 py-3">
                    <span
                      data-testid="situacao"
                      class="rounded-full px-3 py-1 text-xs font-semibold"
                      [class.bg-emerald-100]="aluno.situacao === SituacaoAluno.APTO"
                      [class.text-emerald-700]="aluno.situacao === SituacaoAluno.APTO"
                      [class.bg-amber-100]="aluno.situacao === SituacaoAluno.PENDENTE"
                      [class.text-amber-700]="aluno.situacao === SituacaoAluno.PENDENTE"
                    >
                      {{ aluno.situacao === SituacaoAluno.APTO ? 'Apto' : 'Pendente' }}
                    </span>
                  </td>
                  <td class="px-4 py-3">
                    <div class="flex justify-end gap-2">
                      <button
                        type="button"
                        data-testid="baixar-extrato"
                        class="whitespace-nowrap rounded-lg border border-blue-600 px-3 py-1.5 text-xs font-medium text-blue-600 transition-colors hover:bg-blue-50 disabled:cursor-wait disabled:opacity-60"
                        [disabled]="baixando().has(aluno.id)"
                        (click)="baixarExtrato(aluno, 'pdf')"
                      >
                        {{ baixando().get(aluno.id) === 'pdf' ? 'Gerando…' : 'Extrato PDF' }}
                      </button>
                      <button
                        type="button"
                        data-testid="baixar-extrato-csv"
                        class="whitespace-nowrap rounded-lg border border-blue-600 px-3 py-1.5 text-xs font-medium text-blue-600 transition-colors hover:bg-blue-50 disabled:cursor-wait disabled:opacity-60"
                        [disabled]="baixando().has(aluno.id)"
                        (click)="baixarExtrato(aluno, 'csv')"
                      >
                        {{ baixando().get(aluno.id) === 'csv' ? 'Gerando…' : 'Extrato CSV' }}
                      </button>
                      <app-menu-acoes
                        [itens]="acoesPorAluno().get(aluno.id) ?? []"
                        [aberto]="menuAbertoId() === aluno.id"
                        [rotulo]="'Mais ações para ' + aluno.nome"
                        (alternar)="alternarMenu(aluno.id)"
                        (fechar)="fecharMenu(aluno.id)"
                        (selecionar)="executarAcao(aluno, $event)"
                      />
                    </div>
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>

        <div class="mt-4 flex items-center justify-between text-sm text-slate-500">
          <span>Página {{ p.number + 1 }} de {{ p.totalPages || 1 }} · {{ p.totalElements }} aluno(s)</span>
          <div class="flex gap-2">
            <button
              type="button"
              data-testid="pagina-anterior"
              class="rounded-lg border border-slate-300 px-3 py-1.5 disabled:cursor-not-allowed disabled:opacity-50"
              [disabled]="p.first"
              (click)="mudarPagina(p.number - 1)"
            >
              Anterior
            </button>
            <button
              type="button"
              data-testid="proxima-pagina"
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
export class AlunosComponent implements OnInit, OnDestroy {
  protected readonly SituacaoAluno = SituacaoAluno;
  protected readonly pagina = signal<Page<AlunoResumoResponse> | null>(null);
  protected readonly carregando = signal(true);
  protected readonly baixando = signal<ReadonlyMap<number, FormatoExtrato>>(new Map());
  protected readonly cadastroAberto = signal(false);
  protected readonly menuAbertoId = signal<number | null>(null);
  protected readonly alunoRedefinicao = signal<AlunoResumoResponse | null>(null);
  protected readonly alunoStatusConta = signal<AlunoResumoResponse | null>(null);

  /** Itens do menu de cada linha, conforme o estado da conta (computed, nunca método no template). */
  protected readonly acoesPorAluno = computed(
    () =>
      new Map((this.pagina()?.content ?? []).map((aluno) => [aluno.id, aluno.ativo ? ACOES_CONTA_ATIVA : ACOES_CONTA_INATIVA])),
  );
  protected termoBusca = '';
  protected situacaoFiltro: SituacaoAluno | undefined;
  private paginaAtual = 0;

  private readonly alunosService = inject(AlunosCoordenacaoService);
  private readonly extratoService = inject(ExtratoService);

  private readonly buscaSubject = new Subject<string>();
  private readonly buscaSubscription: Subscription = this.buscaSubject
    .pipe(debounceTime(300), distinctUntilChanged())
    .subscribe(() => {
      this.paginaAtual = 0;
      this.carregar();
    });

  ngOnInit(): void {
    this.carregar();
  }

  ngOnDestroy(): void {
    this.buscaSubscription.unsubscribe();
  }

  aoDigitarBusca(termo: string): void {
    this.buscaSubject.next(termo);
  }

  aoMudarFiltro(): void {
    this.paginaAtual = 0;
    this.carregar();
  }

  aoFecharCadastro(cadastrou: boolean): void {
    this.cadastroAberto.set(false);
    if (cadastrou) {
      this.carregar();
    }
  }

  alternarMenu(alunoId: number): void {
    this.menuAbertoId.update((aberto) => (aberto === alunoId ? null : alunoId));
  }

  /** Só fecha se ainda for o menu aberto: o clique que abre o menu de outra linha também chega aqui como clique fora. */
  fecharMenu(alunoId: number): void {
    if (this.menuAbertoId() === alunoId) {
      this.menuAbertoId.set(null);
    }
  }

  executarAcao(aluno: AlunoResumoResponse, acao: string): void {
    this.menuAbertoId.set(null);
    if (acao === ACAO_REDEFINIR_SENHA) {
      this.alunoRedefinicao.set(aluno);
    } else if (acao === ACAO_INATIVAR_CONTA || acao === ACAO_REATIVAR_CONTA) {
      this.alunoStatusConta.set(aluno);
    }
  }

  /** Atualiza só a linha do aluno com o estado devolvido, sem recarregar a página. */
  aoFecharStatusConta(resultado: StatusContaResponse | null): void {
    this.alunoStatusConta.set(null);
    if (resultado === null) {
      return;
    }
    this.pagina.update((pagina) =>
      pagina === null
        ? null
        : {
            ...pagina,
            content: pagina.content.map((aluno) => (aluno.id === resultado.id ? { ...aluno, ativo: resultado.ativo } : aluno)),
          },
    );
  }

  mudarPagina(pagina: number): void {
    this.paginaAtual = pagina;
    this.carregar();
  }

  percentual(aluno: AlunoResumoResponse): number {
    if (!aluno.cargaHorariaExigida) {
      return 0;
    }
    return Math.min((aluno.horasAprovadas / aluno.cargaHorariaExigida) * 100, 100);
  }

  baixarExtrato(aluno: AlunoResumoResponse, formato: FormatoExtrato): void {
    this.baixando.update((emAndamento) => new Map(emAndamento).set(aluno.id, formato));
    const concluir = () =>
      this.baixando.update((emAndamento) => {
        const restantes = new Map(emAndamento);
        restantes.delete(aluno.id);
        return restantes;
      });
    const download =
      formato === 'pdf'
        ? this.extratoService.baixarExtratoDoAluno(aluno.id)
        : this.extratoService.baixarExtratoDoAlunoCsv(aluno.id);
    download.subscribe({ complete: concluir, error: concluir });
  }

  private carregar(): void {
    this.carregando.set(true);
    this.alunosService
      .listar(this.paginaAtual, TAMANHO_PAGINA_ALUNOS, this.termoBusca.trim() || undefined, this.situacaoFiltro)
      .subscribe({
        next: (pagina) => {
          this.pagina.set(pagina);
          this.carregando.set(false);
        },
        error: () => this.carregando.set(false),
      });
  }
}
