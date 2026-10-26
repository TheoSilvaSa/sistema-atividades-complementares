import { Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';

import { NavBarComponent, NavLink } from '../../../shared/components/nav-bar/nav-bar.component';

@Component({
  selector: 'app-coordenacao-layout',
  standalone: true,
  imports: [RouterOutlet, NavBarComponent],
  template: `
    <app-nav-bar titulo="Coordenação" [links]="links" loginPath="/coordenacao/login" ajustesPath="/coordenacao/ajustes" />
    <main class="mx-auto max-w-6xl px-6 py-8">
      <router-outlet />
    </main>
  `,
})
export class CoordenacaoLayoutComponent {
  protected readonly links: NavLink[] = [
    { label: 'Dashboard', path: '/coordenacao/dashboard' },
    { label: 'Triagem', path: '/coordenacao/triagem' },
    { label: 'Alunos', path: '/coordenacao/alunos' },
    { label: 'Categorias', path: '/coordenacao/categorias' },
    { label: 'Cursos', path: '/coordenacao/cursos' },
  ];
}
