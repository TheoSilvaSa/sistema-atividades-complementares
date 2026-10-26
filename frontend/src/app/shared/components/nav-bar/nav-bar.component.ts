import { Component, ElementRef, HostListener, Input, ViewChild, inject, signal } from '@angular/core';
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
        <div #menuUsuario class="relative">
          <button
            #botaoMenuUsuario
            type="button"
            data-testid="botao-menu-usuario"
            class="flex items-center gap-1 text-sm text-slate-500 transition-colors hover:text-slate-700"
            aria-haspopup="menu"
            aria-controls="menu-usuario"
            [attr.aria-expanded]="menuAberto()"
            (click)="alternarMenu()"
          >
            {{ authService.usuarioAtual()?.email }}
            <span class="text-xs" aria-hidden="true">▾</span>
          </button>
          @if (menuAberto()) {
            <div
              id="menu-usuario"
              role="menu"
              class="absolute right-0 z-20 mt-2 w-44 overflow-hidden rounded-xl border border-slate-200 bg-white py-1 shadow-xl"
            >
              <a
                role="menuitem"
                data-testid="item-ajustes"
                [routerLink]="ajustesPath"
                class="block px-4 py-2 text-sm text-slate-700 transition-colors hover:bg-slate-50 hover:text-blue-600"
                (click)="menuAberto.set(false)"
              >
                Ajustes
              </a>
            </div>
          }
        </div>
        <button type="button" class="text-sm font-medium text-red-600 hover:text-red-700" (click)="sair()">Sair</button>
      </div>
    </nav>
  `,
})
export class NavBarComponent {
  @Input() titulo = '';
  @Input() links: NavLink[] = [];
  @Input() loginPath = '/login';
  @Input() ajustesPath = '';

  @ViewChild('menuUsuario', { static: true }) private readonly menuUsuario!: ElementRef<HTMLElement>;
  @ViewChild('botaoMenuUsuario', { static: true }) private readonly botaoMenuUsuario!: ElementRef<HTMLButtonElement>;

  protected readonly authService = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly menuAberto = signal(false);

  alternarMenu(): void {
    this.menuAberto.update((aberto) => !aberto);
  }

  sair(): void {
    this.authService.logout();
    this.router.navigate([this.loginPath]);
  }

  /** O sino de notificações é projetado no ng-content: clicar nele fecha este menu, e vice-versa. */
  @HostListener('document:click', ['$event'])
  fecharAoClicarFora(evento: MouseEvent): void {
    if (this.menuAberto() && !this.menuUsuario.nativeElement.contains(evento.target as Node)) {
      this.menuAberto.set(false);
    }
  }

  @HostListener('document:keydown.escape')
  fecharComEsc(): void {
    if (this.menuAberto()) {
      this.menuAberto.set(false);
      this.botaoMenuUsuario.nativeElement.focus();
    }
  }
}
