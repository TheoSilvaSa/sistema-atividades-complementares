import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  ElementRef,
  EventEmitter,
  HostListener,
  Input,
  OnDestroy,
  Output,
  ViewChild,
  inject,
  signal,
} from '@angular/core';

import { AlunoResumoResponse, StatusContaResponse } from '../../../core/models/dto';
import { ProblemDetail } from '../../../core/models/problem-detail';
import { AlunosCoordenacaoService } from '../../../core/services/alunos-coordenacao.service';

const MENSAGEM_ERRO_GENERICA = 'Não foi possível alterar a conta. Tente novamente.';

/**
 * Confirmação de inativar ou reativar a conta, conforme o estado atual do aluno. Mesmas regras do modal de
 * redefinição: fecha só pelos botões, prende o foco e o devolve ao fechar.
 */
@Component({
  selector: 'app-status-conta-modal',
  standalone: true,
  template: `
    <div class="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/40 p-4">
      <div
        #dialogo
        role="dialog"
        aria-modal="true"
        aria-labelledby="status-conta-titulo"
        tabindex="-1"
        class="w-full max-w-lg rounded-2xl bg-white p-6 shadow-xl outline-none"
      >
        <h2 id="status-conta-titulo" class="mb-2 text-base font-semibold text-slate-800">
          {{ aluno.ativo ? 'Inativar conta' : 'Reativar conta' }}
        </h2>
        <p data-testid="confirmacao-status-conta" class="text-sm text-slate-600">
          @if (aluno.ativo) {
            Inativar a conta de <strong>{{ aluno.nome }}</strong>? O aluno perderá o acesso imediatamente. Os dados
            serão mantidos.
          } @else {
            Reativar a conta de <strong>{{ aluno.nome }}</strong>? O aluno voltará a entrar com a mesma senha.
          }
        </p>

        @if (erroServidor()) {
          <p data-testid="erro-servidor" role="alert" class="mt-4 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">
            {{ erroServidor() }}
          </p>
        }

        <div class="mt-6 flex justify-end gap-2">
          <button
            type="button"
            data-testid="cancelar-status-conta"
            class="rounded-lg border border-slate-300 px-4 py-2 text-sm text-slate-600 hover:bg-slate-50"
            [disabled]="enviando()"
            (click)="fechar.emit(null)"
          >
            Cancelar
          </button>
          <button
            type="button"
            data-testid="confirmar-status-conta"
            class="rounded-lg px-4 py-2 text-sm font-medium text-white transition-colors disabled:cursor-not-allowed disabled:opacity-60"
            [class.bg-red-600]="aluno.ativo"
            [class.hover:bg-red-700]="aluno.ativo"
            [class.bg-blue-600]="!aluno.ativo"
            [class.hover:bg-blue-700]="!aluno.ativo"
            [disabled]="enviando()"
            (click)="confirmar()"
          >
            @if (enviando()) {
              Salvando...
            } @else {
              {{ aluno.ativo ? 'Inativar conta' : 'Reativar conta' }}
            }
          </button>
        </div>
      </div>
    </div>
  `,
})
export class StatusContaModalComponent implements OnDestroy {
  @Input({ required: true }) aluno!: AlunoResumoResponse;
  /** Emite o novo estado da conta, ou null ao cancelar. */
  @Output() readonly fechar = new EventEmitter<StatusContaResponse | null>();

  protected readonly enviando = signal(false);
  protected readonly erroServidor = signal<string | null>(null);

  private readonly alunosService = inject(AlunosCoordenacaoService);

  private elementoDialogo: HTMLElement | null = null;
  private readonly focoAnterior: HTMLElement | null =
    document.activeElement instanceof HTMLElement ? document.activeElement : null;

  @ViewChild('dialogo')
  set dialogo(ref: ElementRef<HTMLElement> | undefined) {
    const elemento = ref?.nativeElement ?? null;
    if (elemento !== this.elementoDialogo) {
      this.elementoDialogo = elemento;
      elemento?.focus();
    }
  }

  ngOnDestroy(): void {
    if (this.focoAnterior?.isConnected) {
      this.focoAnterior.focus();
    }
  }

  @HostListener('document:focusin', ['$event'])
  onFocusIn(event: FocusEvent): void {
    if (this.elementoDialogo && !this.elementoDialogo.contains(event.target as Node)) {
      this.elementoDialogo.focus();
    }
  }

  confirmar(): void {
    if (this.enviando()) {
      return;
    }
    this.erroServidor.set(null);
    this.enviando.set(true);
    const requisicao = this.aluno.ativo
      ? this.alunosService.inativar(this.aluno.id)
      : this.alunosService.reativar(this.aluno.id);
    requisicao.subscribe({
      next: (resultado) => {
        this.enviando.set(false);
        this.fechar.emit(resultado);
      },
      error: (erro: HttpErrorResponse) => {
        this.enviando.set(false);
        if (erro.status !== 401) {
          this.erroServidor.set(mensagemDoErro(erro));
        }
      },
    });
  }
}

function mensagemDoErro(erro: HttpErrorResponse): string {
  const problem = erro.error as ProblemDetail | null;
  if (erro.status === 404) {
    return 'Aluno não encontrado. Atualize a listagem e tente novamente.';
  }
  if (erro.status === 422 && problem?.detail) {
    return problem.detail;
  }
  return MENSAGEM_ERRO_GENERICA;
}
