import { Routes } from '@angular/router';

import { alunoGuard } from './core/guards/aluno.guard';
import { coordenadorGuard } from './core/guards/coordenador.guard';
import { trocaSenhaGuard } from './core/guards/troca-senha.guard';

export const routes: Routes = [
  { path: '', redirectTo: 'login', pathMatch: 'full' },

  {
    path: 'login',
    loadComponent: () => import('./features/auth/login-aluno/login-aluno.component').then((m) => m.LoginAlunoComponent),
  },
  {
    path: 'coordenacao/login',
    loadComponent: () =>
      import('./features/auth/login-coordenacao/login-coordenacao.component').then((m) => m.LoginCoordenacaoComponent),
  },
  {
    path: 'trocar-senha',
    canActivate: [trocaSenhaGuard],
    loadComponent: () =>
      import('./features/shared/troca-senha-obrigatoria/troca-senha-obrigatoria.component').then(
        (m) => m.TrocaSenhaObrigatoriaComponent,
      ),
  },
  {
    path: 'acesso-negado',
    loadComponent: () =>
      import('./features/shared/acesso-negado/acesso-negado.component').then((m) => m.AcessoNegadoComponent),
  },

  {
    path: 'aluno',
    canActivate: [alunoGuard],
    loadComponent: () => import('./features/aluno/aluno-layout/aluno-layout.component').then((m) => m.AlunoLayoutComponent),
    children: [
      { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
      {
        path: 'dashboard',
        loadComponent: () =>
          import('./features/aluno/dashboard-aluno/dashboard-aluno.component').then((m) => m.DashboardAlunoComponent),
      },
      {
        path: 'upload',
        loadComponent: () =>
          import('./features/aluno/upload-certificado/upload-certificado.component').then((m) => m.UploadCertificadoComponent),
      },
      {
        path: 'historico',
        loadComponent: () => import('./features/aluno/historico/historico.component').then((m) => m.HistoricoComponent),
      },
      {
        path: 'ajustes',
        loadComponent: () => import('./features/shared/ajustes/ajustes.component').then((m) => m.AjustesComponent),
      },
    ],
  },

  {
    path: 'coordenacao',
    canActivate: [coordenadorGuard],
    loadComponent: () =>
      import('./features/coordenacao/coordenacao-layout/coordenacao-layout.component').then((m) => m.CoordenacaoLayoutComponent),
    children: [
      { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
      {
        path: 'dashboard',
        loadComponent: () =>
          import('./features/coordenacao/dashboard-coordenacao/dashboard-coordenacao.component').then(
            (m) => m.DashboardCoordenacaoComponent,
          ),
      },
      {
        path: 'triagem',
        loadComponent: () => import('./features/coordenacao/triagem/triagem.component').then((m) => m.TriagemComponent),
      },
      {
        path: 'protocolos/:id',
        loadComponent: () =>
          import('./features/coordenacao/split-screen/split-screen.component').then((m) => m.SplitScreenComponent),
      },
      {
        path: 'alunos',
        loadComponent: () => import('./features/coordenacao/alunos/alunos.component').then((m) => m.AlunosComponent),
      },
      {
        path: 'categorias',
        loadComponent: () => import('./features/coordenacao/categorias/categorias.component').then((m) => m.CategoriasComponent),
      },
      {
        path: 'cursos',
        loadComponent: () => import('./features/coordenacao/cursos/cursos.component').then((m) => m.CursosComponent),
      },
      {
        path: 'ajustes',
        loadComponent: () => import('./features/shared/ajustes/ajustes.component').then((m) => m.AjustesComponent),
      },
    ],
  },

  { path: '**', redirectTo: 'login' },
];
