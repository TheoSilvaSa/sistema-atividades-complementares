import { Component, inject } from '@angular/core';
import { Router } from '@angular/router';

import { Role } from '../../../core/models/enums';
import { AuthService } from '../../../core/services/auth.service';

@Component({
  selector: 'app-acesso-negado',
  standalone: true,
  template: `
    <div class="flex min-h-screen flex-col items-center justify-center gap-4 bg-slate-50 px-6 text-center">
      <div class="rounded-full bg-red-100 p-4 text-3xl">🚫</div>
      <h1 class="text-xl font-semibold text-slate-800">Acesso não autorizado</h1>
      <p class="max-w-md text-sm text-slate-500">
        Sua conta não tem permissão para acessar essa área do sistema. Verifique se você está no portal correto.
      </p>
      <button
        type="button"
        class="mt-2 rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700"
        (click)="voltarParaMeuPortal()"
      >
        Voltar para o meu portal
      </button>
    </div>
  `,
})
export class AcessoNegadoComponent {
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);

  voltarParaMeuPortal(): void {
    const role = this.authService.role();
    if (role === Role.ROLE_ALUNO) {
      this.router.navigate(['/aluno/dashboard']);
    } else if (role === Role.ROLE_COORDENADOR) {
      this.router.navigate(['/coordenacao/dashboard']);
    } else {
      this.router.navigate(['/login']);
    }
  }
}
