import { Component, Input, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive } from '@angular/router';

import { AuthService } from '../../../core/services/auth.service';

export interface NavLink {
  label: string;
  path: string;
}

@Component({
  selector: 'app-nav-bar',
  standalone: true,
  imports: [RouterLink, RouterLinkActive],
  template: `
    <nav class="flex items-center justify-between border-b border-slate-200 bg-white px-6 py-3">
      <div class="flex items-center gap-8">
        <span class="font-semibold text-slate-800">{{ titulo }}</span>
        <div class="flex gap-4">
          @for (link of links; track link.path) {
            <a
              [routerLink]="link.path"
              routerLinkActive="text-blue-600 font-semibold"
              class="text-sm text-slate-600 transition-colors hover:text-blue-600"
            >
              {{ link.label }}
            </a>
          }
        </div>
      </div>
      <div class="flex items-center gap-4">
        <ng-content />
        <span class="text-sm text-slate-500">{{ authService.usuarioAtual()?.email }}</span>
        <button type="button" class="text-sm font-medium text-red-600 hover:text-red-700" (click)="sair()">Sair</button>
      </div>
    </nav>
  `,
})
export class NavBarComponent {
  @Input() titulo = '';
  @Input() links: NavLink[] = [];
  @Input() loginPath = '/login';

  protected readonly authService = inject(AuthService);
  private readonly router = inject(Router);

  sair(): void {
    this.authService.logout();
    this.router.navigate([this.loginPath]);
  }
}
