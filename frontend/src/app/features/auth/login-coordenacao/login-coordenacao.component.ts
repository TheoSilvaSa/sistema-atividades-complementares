import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { AuthService } from '../../../core/services/auth.service';
import { NotificationService } from '../../../core/services/notification.service';
import { CODIGO_CONTA_INATIVA, ProblemDetail } from '../../../core/models/problem-detail';
import { MENSAGEM_CONTA_INATIVA, SessaoService } from '../../../core/services/sessao.service';

@Component({
  selector: 'app-login-coordenacao',
  standalone: true,
  imports: [FormsModule, RouterLink],
  template: `
    <div class="flex min-h-screen items-center justify-center bg-gradient-to-br from-slate-900 to-slate-700 px-4">
      <div class="w-full max-w-sm rounded-2xl bg-white p-8 shadow-xl">
        <div class="mb-6 text-center">
          <div class="mx-auto mb-3 flex h-12 w-12 items-center justify-center rounded-full bg-slate-800 text-2xl text-white">🛡️</div>
          <h1 class="text-xl font-semibold text-slate-800">Portal da Coordenação</h1>
          <p class="mt-1 text-sm text-slate-500">Acesso administrativo — triagem, auditoria e relatórios</p>
        </div>

        <form (ngSubmit)="entrar()" class="flex flex-col gap-4">
          <div>
            <label class="mb-1 block text-sm font-medium text-slate-700" for="email">E-mail</label>
            <input
              id="email"
              name="email"
              type="email"
              required
              [(ngModel)]="email"
              class="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-slate-700 focus:outline-none focus:ring-1 focus:ring-slate-700"
              placeholder="voce@coordenacao.edu.br"
            />
          </div>
          <div>
            <label class="mb-1 block text-sm font-medium text-slate-700" for="senha">Senha</label>
            <input
              id="senha"
              name="senha"
              type="password"
              required
              [(ngModel)]="senha"
              class="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-slate-700 focus:outline-none focus:ring-1 focus:ring-slate-700"
              placeholder="••••••••"
            />
          </div>

          @if (aviso()) {
            <p data-testid="aviso-sessao" role="status" class="rounded-lg bg-amber-50 px-3 py-2 text-sm text-amber-800">
              {{ aviso() }}
            </p>
          }

          @if (erro()) {
            <p class="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{{ erro() }}</p>
          }

          <button
            type="submit"
            [disabled]="carregando()"
            class="mt-2 rounded-lg bg-slate-800 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-slate-900 disabled:cursor-not-allowed disabled:opacity-60"
          >
            {{ carregando() ? 'Entrando...' : 'Entrar' }}
          </button>
        </form>

        <p class="mt-6 text-center text-xs text-slate-400">
          É aluno? <a routerLink="/login" class="font-medium text-slate-700 hover:underline">Acesse o portal do aluno</a>
        </p>
      </div>
    </div>
  `,
})
export class LoginCoordenacaoComponent {
  protected email = '';
  protected senha = '';
  protected readonly carregando = signal(false);
  protected readonly erro = signal<string | null>(null);

  private readonly authService = inject(AuthService);
  private readonly notification = inject(NotificationService);
  private readonly router = inject(Router);
  private readonly sessaoService = inject(SessaoService);

  /** Motivo do encerramento da sessão anterior (ex.: senha alterada), exibido aqui no lugar do toast. */
  protected readonly aviso = signal<string | null>(this.sessaoService.consumirAvisoLogin());

  entrar(): void {
    if (!this.email || !this.senha) {
      return;
    }
    this.carregando.set(true);
    this.erro.set(null);
    this.aviso.set(null);

    this.authService.loginCoordenador({ email: this.email, senha: this.senha }).subscribe({
      next: (resposta) => {
        this.carregando.set(false);
        if (!resposta.trocaSenhaObrigatoria) {
          this.notification.sucesso('Login realizado com sucesso!');
        }
        this.router.navigate(['/coordenacao/dashboard']);
      },
      error: (err: unknown) => {
        this.carregando.set(false);
        this.erro.set(this.interpretarErro(err));
      },
    });
  }

  private interpretarErro(err: unknown): string {
    if (err instanceof Error && err.message === 'ACESSO_NAO_AUTORIZADO') {
      return 'Este portal é exclusivo para coordenadores. Alunos devem acessar o portal do aluno.';
    }
    const status = (err as { status?: number })?.status;
    if (status === 401 && (err as { error?: ProblemDetail })?.error?.codigo === CODIGO_CONTA_INATIVA) {
      return MENSAGEM_CONTA_INATIVA;
    }
    if (status === 401) {
      return 'E-mail ou senha inválidos.';
    }
    return 'Não foi possível entrar. Tente novamente.';
  }
}
