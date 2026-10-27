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

import { AlunoResumoResponse, SenhaRedefinidaResponse } from '../../../core/models/dto';
import { ProblemDetail } from '../../../core/models/problem-detail';
import { AlunosCoordenacaoService } from '../../../core/services/alunos-coordenacao.service';
import { SenhaProvisoriaComponent } from './senha-provisoria.component';

const MENSAGEM_ERRO_GENERICA = 'Não foi possível redefinir a senha. Tente novamente.';

/**
 * Redefinição em dois passos: confirmação e senha provisória. A senha só existe neste componente e é exibida uma
 * única vez; por isso o modal não fecha por Esc nem por clique no fundo, só pelos botões.
 */
@Component({
  selector: 'app-redefinir-senha-modal',
  standalone: true,
  imports: [SenhaProvisoriaComponent],
  template: `
    <div class="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/40 p-4">
      <div
        #dialogo
        role="dialog"
        aria-modal="true"
        aria-labelledby="redefinir-senha-titulo"
        tabindex="-1"
        class="max-h-[90vh] w-full max-w-lg overflow-y-auto rounded-2xl bg-white p-6 shadow-xl outline-none"
      >
        @if (senhaRedefinida(); as resultado) {
          <h2 id="redefinir-senha-titulo" class="mb-1 text-base font-semibold text-slate-800">Nova senha gerada</h2>
          <p class="mb-4 text-sm text-slate-600">
            {{ resultado.nome }} ({{ resultado.email }}) deve entrar com a senha provisória abaixo.
          </p>

          <app-senha-provisoria [senha]="resultado.senhaProvisoria" />

          <div class="mt-6 flex justify-end">
            <button
              type="button"
              data-testid="fechar-senha"
              class="rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700"
              (click)="fechar.emit()"
            >
              Fechar
            </button>
          </div>
        } @else {
          <h2 id="redefinir-senha-titulo" class="mb-2 text-base font-semibold text-slate-800">Redefinir senha</h2>
          <p data-testid="confirmacao-redefinicao" class="text-sm text-slate-600">
            Gerar nova senha para <strong>{{ aluno.nome }}</strong>? A senha atual deixará de funcionar e o aluno terá
            que trocá-la no próximo acesso.
          </p>

          @if (erroServidor()) {
            <p data-testid="erro-servidor" role="alert" class="mt-4 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">
              {{ erroServidor() }}
            </p>
          }

          <div class="mt-6 flex justify-end gap-2">
            <button
              type="button"
              data-testid="cancelar-redefinicao"
              class="rounded-lg border border-slate-300 px-4 py-2 text-sm text-slate-600 hover:bg-slate-50"
              [disabled]="enviando()"
              (click)="fechar.emit()"
            >
              Cancelar
            </button>
            <button
              type="button"
              data-testid="confirmar-redefinicao"
              class="rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-blue-700 disabled:cursor-not-allowed disabled:opacity-60"
              [disabled]="enviando()"
              (click)="confirmar()"
            >
              {{ enviando() ? 'Gerando...' : 'Gerar nova senha' }}
            </button>
          </div>
        }
      </div>
    </div>
  `,
})
export class RedefinirSenhaModalComponent implements OnDestroy {
  @Input({ required: true }) aluno!: AlunoResumoResponse;
  @Output() readonly fechar = new EventEmitter<void>();

  protected readonly enviando = signal(false);
  protected readonly erroServidor = signal<string | null>(null);
  protected readonly senhaRedefinida = signal<SenhaRedefinidaResponse | null>(null);

  private readonly alunosService = inject(AlunosCoordenacaoService);

  private elementoDialogo: HTMLElement | null = null;
  private readonly focoAnterior: HTMLElement | null =
    document.activeElement instanceof HTMLElement ? document.activeElement : null;

  /** A consulta é refeita a cada troca de passo; o foco só vai para o diálogo na primeira vez, para não tirá-lo do Copiar. */
  @ViewChild('dialogo')
  set dialogo(ref: ElementRef<HTMLElement> | undefined) {
    const elemento = ref?.nativeElement ?? null;
    if (elemento !== this.elementoDialogo) {
      this.elementoDialogo = elemento;
      elemento?.focus();
    }
  }

  ngOnDestroy(): void {
    this.senhaRedefinida.set(null);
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
    this.alunosService.redefinirSenha(this.aluno.id).subscribe({
      next: (resultado) => {
        this.enviando.set(false);
        this.senhaRedefinida.set(resultado);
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
