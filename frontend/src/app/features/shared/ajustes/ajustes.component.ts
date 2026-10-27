import { HttpErrorResponse } from '@angular/common/http';
import { Component, EventEmitter, Input, Output, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { ProblemDetail } from '../../../core/models/problem-detail';
import { NotificationService } from '../../../core/services/notification.service';
import { UsuarioService } from '../../../core/services/usuario.service';

export const TAMANHO_MINIMO_SENHA = 8;
export const TAMANHO_MAXIMO_SENHA = 72;

type CampoSenha = 'senhaAtual' | 'novaSenha' | 'confirmacao';
type ErrosSenha = Partial<Record<CampoSenha, string>>;

const MENSAGEM_ERRO_GENERICA = 'Não foi possível alterar a senha. Tente novamente.';

@Component({
  selector: 'app-ajustes',
  standalone: true,
  imports: [FormsModule],
  template: `
    @if (obrigatorio) {
      <h1 class="mb-1 text-xl font-semibold text-slate-800">Troque sua senha provisória</h1>
      <p data-testid="aviso-troca-obrigatoria" class="mb-6 max-w-md text-sm text-slate-600">
        Você está usando uma senha provisória gerada pela coordenação. Por segurança, defina uma senha pessoal
        antes de continuar. Em "Senha atual", informe a senha provisória que você recebeu.
      </p>
    } @else {
      <h1 class="mb-1 text-xl font-semibold text-slate-800">Ajustes</h1>
      <p class="mb-6 text-sm text-slate-500">Gerencie os dados de acesso da sua conta.</p>
    }

    <section class="max-w-md rounded-2xl bg-white p-6 shadow-sm" aria-labelledby="titulo-alterar-senha">
      <h2 id="titulo-alterar-senha" class="mb-1 text-base font-semibold text-slate-800">Alterar senha</h2>
      <p class="mb-5 text-xs text-slate-500">
        A nova senha deve ter no mínimo {{ tamanhoMinimo }} caracteres, com letras e números.
      </p>

      <form (ngSubmit)="salvar()" class="flex flex-col gap-4" novalidate>
        <div>
          <label class="mb-1 block text-sm font-medium text-slate-700" for="senhaAtual">
            {{ obrigatorio ? 'Senha atual (provisória)' : 'Senha atual' }}
          </label>
          <input
            id="senhaAtual"
            name="senhaAtual"
            type="password"
            autocomplete="current-password"
            [(ngModel)]="senhaAtual"
            [attr.aria-invalid]="!!erros().senhaAtual"
            [attr.aria-describedby]="erros().senhaAtual ? 'erro-senhaAtual' : null"
            [class]="classeCampo('senhaAtual')"
          />
          @if (erros().senhaAtual) {
            <p id="erro-senhaAtual" class="mt-1 text-xs text-red-600">{{ erros().senhaAtual }}</p>
          }
        </div>

        <div>
          <label class="mb-1 block text-sm font-medium text-slate-700" for="novaSenha">Nova senha</label>
          <input
            id="novaSenha"
            name="novaSenha"
            type="password"
            autocomplete="new-password"
            [(ngModel)]="novaSenha"
            [attr.aria-invalid]="!!erros().novaSenha"
            [attr.aria-describedby]="erros().novaSenha ? 'erro-novaSenha' : null"
            [class]="classeCampo('novaSenha')"
          />
          @if (erros().novaSenha) {
            <p id="erro-novaSenha" class="mt-1 text-xs text-red-600">{{ erros().novaSenha }}</p>
          }
        </div>

        <div>
          <label class="mb-1 block text-sm font-medium text-slate-700" for="confirmacao">Confirmar nova senha</label>
          <input
            id="confirmacao"
            name="confirmacao"
            type="password"
            autocomplete="new-password"
            [(ngModel)]="confirmacao"
            [attr.aria-invalid]="!!erros().confirmacao"
            [attr.aria-describedby]="erros().confirmacao ? 'erro-confirmacao' : null"
            [class]="classeCampo('confirmacao')"
          />
          @if (erros().confirmacao) {
            <p id="erro-confirmacao" class="mt-1 text-xs text-red-600">{{ erros().confirmacao }}</p>
          }
        </div>

        @if (erroServidor()) {
          <p data-testid="erro-servidor" role="alert" class="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">
            {{ erroServidor() }}
          </p>
        }

        <button
          type="submit"
          [disabled]="enviando()"
          class="mt-2 self-start rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-blue-700 disabled:cursor-not-allowed disabled:opacity-60"
        >
          {{ enviando() ? 'Salvando...' : 'Alterar senha' }}
        </button>
      </form>
    </section>
  `,
})
export class AjustesComponent {
  /** Modo da troca obrigatória da senha provisória: muda os textos e avisa quem usa o componente ao concluir. */
  @Input() obrigatorio = false;
  @Output() readonly senhaAlterada = new EventEmitter<void>();

  protected readonly tamanhoMinimo = TAMANHO_MINIMO_SENHA;
  protected senhaAtual = '';
  protected novaSenha = '';
  protected confirmacao = '';
  protected readonly enviando = signal(false);
  protected readonly erros = signal<ErrosSenha>({});
  protected readonly erroServidor = signal<string | null>(null);

  private readonly usuarioService = inject(UsuarioService);
  private readonly notification = inject(NotificationService);

  salvar(): void {
    if (this.enviando()) {
      return;
    }
    this.erroServidor.set(null);
    const erros = this.validar();
    this.erros.set(erros);
    if (Object.keys(erros).length > 0) {
      return;
    }

    this.enviando.set(true);
    this.usuarioService.alterarSenha({ senhaAtual: this.senhaAtual, novaSenha: this.novaSenha }).subscribe({
      next: () => {
        this.enviando.set(false);
        this.limpar();
        this.notification.sucesso('Senha alterada com sucesso');
        this.senhaAlterada.emit();
      },
      error: (erro: HttpErrorResponse) => {
        this.enviando.set(false);
        if (erro.status !== 401) {
          this.erroServidor.set(this.mensagemDoErro(erro));
        }
      },
    });
  }

  protected classeCampo(campo: CampoSenha): string {
    const base = 'w-full rounded-lg border px-3 py-2 text-sm focus:outline-none focus:ring-1';
    return this.erros()[campo]
      ? `${base} border-red-400 focus:border-red-500 focus:ring-red-500`
      : `${base} border-slate-300 focus:border-blue-500 focus:ring-blue-500`;
  }

  private validar(): ErrosSenha {
    const erros: ErrosSenha = {};

    if (!this.senhaAtual.trim()) {
      erros.senhaAtual = 'Informe a senha atual.';
    }

    if (!this.novaSenha.trim()) {
      erros.novaSenha = 'Informe a nova senha.';
    } else if (this.novaSenha.length < TAMANHO_MINIMO_SENHA || this.novaSenha.length > TAMANHO_MAXIMO_SENHA) {
      erros.novaSenha = `A nova senha deve ter entre ${TAMANHO_MINIMO_SENHA} e ${TAMANHO_MAXIMO_SENHA} caracteres.`;
    } else if (!/\p{L}/u.test(this.novaSenha) || !/\d/.test(this.novaSenha)) {
      erros.novaSenha = 'A nova senha deve conter letras e números.';
    } else if (this.novaSenha === this.senhaAtual) {
      erros.novaSenha = 'A nova senha deve ser diferente da atual.';
    }

    if (this.confirmacao !== this.novaSenha) {
      erros.confirmacao = 'A confirmação não confere com a nova senha.';
    }

    return erros;
  }

  private mensagemDoErro(erro: HttpErrorResponse): string {
    const problem = erro.error as ProblemDetail | null;
    if (erro.status === 422 && problem?.detail) {
      return problem.detail;
    }
    if (erro.status === 400 && problem?.errors && Object.keys(problem.errors).length > 0) {
      return Object.values(problem.errors).join(' ');
    }
    return MENSAGEM_ERRO_GENERICA;
  }

  private limpar(): void {
    this.senhaAtual = '';
    this.novaSenha = '';
    this.confirmacao = '';
    this.erros.set({});
  }
}
