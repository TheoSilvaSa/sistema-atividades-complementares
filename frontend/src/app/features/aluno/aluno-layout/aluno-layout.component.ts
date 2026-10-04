import { Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';

import { NavBarComponent, NavLink } from '../../../shared/components/nav-bar/nav-bar.component';
import { ToastComponent } from '../../../shared/components/toast/toast.component';
import { SinoNotificacoesComponent } from '../sino-notificacoes/sino-notificacoes.component';

@Component({
  selector: 'app-aluno-layout',
  standalone: true,
  imports: [RouterOutlet, NavBarComponent, ToastComponent, SinoNotificacoesComponent],
  template: `
    <app-toast />
    <app-nav-bar titulo="Portal do Aluno" [links]="links" loginPath="/login">
      <app-sino-notificacoes />
    </app-nav-bar>
    <main class="mx-auto max-w-5xl px-6 py-8">
      <router-outlet />
    </main>
  `,
})
export class AlunoLayoutComponent {
  protected readonly links: NavLink[] = [
    { label: 'Dashboard', path: '/aluno/dashboard' },
    { label: 'Enviar Certificado', path: '/aluno/upload' },
    { label: 'Histórico', path: '/aluno/historico' },
  ];
}
