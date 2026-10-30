import { Component, inject } from '@angular/core';
import { Router } from '@angular/router';

import { AuthService } from '../../../core/services/auth.service';
import { rotaDeLogin, rotaInicial } from '../../../core/services/sessao.service';
import { AjustesComponent } from '../ajustes/ajustes.component';

/**
 * Tela de quem entrou com a senha provisória. Fica fora dos layouts de aluno e coordenação, então menus, sino e
 * polling não existem aqui: a única chamada à API é a troca de senha, a mesma liberada pelo back-end.
 */
@Component({
  selector: 'app-troca-senha-obrigatoria',
  standalone: true,
  imports: [AjustesComponent],
  template: `
    <nav class="flex items-center justify-between border-b border-slate-200 bg-white px-6 py-3">
      <span class="font-semibold text-slate-800">Primeiro acesso</span>
      <div class="flex items-center gap-4">
        <span class="text-sm text-slate-500">{{ authService.usuarioAtual()?.email }}</span>
        <button
          type="button"
          data-testid="sair"
          class="text-sm font-medium text-red-600 hover:text-red-700"
          (click)="sair()"
        >
          Sair
        </button>
      </div>
    </nav>
    <main class="mx-auto max-w-5xl px-6 py-8">
      <app-ajustes [obrigatorio]="true" (senhaAlterada)="concluir()" />
    </main>
  `,
})
export class TrocaSenhaObrigatoriaComponent {
  protected readonly authService = inject(AuthService);
  private readonly router = inject(Router);

  /** A flag já foi desligada pelo token novo devolvido na troca (UsuarioService). */
  concluir(): void {
    this.router.navigate([rotaInicial(this.authService.role())]);
  }

  sair(): void {
    const rotaLogin = rotaDeLogin(this.authService.role(), this.router.url);
    this.authService.logout();
    this.router.navigate([rotaLogin]);
  }
}
