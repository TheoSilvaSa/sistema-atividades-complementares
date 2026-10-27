import { Component, computed, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { Role } from '../models/enums';
import { AuthService } from '../services/auth.service';
import { alunoGuard } from './aluno.guard';
import { coordenadorGuard } from './coordenador.guard';
import { trocaSenhaGuard } from './troca-senha.guard';

@Component({ standalone: true, template: '' })
class PaginaVaziaComponent {}

/** Rotas reais com os guards de verdade: a navegação termina numa página, nunca num laço de redirecionamentos. */
describe('guards de sessão e troca de senha obrigatória', () => {
  let router: Router;
  const autenticado = signal(true);
  const role = signal<Role | null>(Role.ROLE_ALUNO);
  const trocaSenhaObrigatoria = signal(false);

  beforeEach(() => {
    autenticado.set(true);
    role.set(Role.ROLE_ALUNO);
    trocaSenhaObrigatoria.set(false);

    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: 'login', component: PaginaVaziaComponent },
          { path: 'coordenacao/login', component: PaginaVaziaComponent },
          { path: 'acesso-negado', component: PaginaVaziaComponent },
          { path: 'trocar-senha', canActivate: [trocaSenhaGuard], component: PaginaVaziaComponent },
          {
            path: 'aluno',
            canActivate: [alunoGuard],
            children: [{ path: 'dashboard', component: PaginaVaziaComponent }],
          },
          {
            path: 'coordenacao',
            canActivate: [coordenadorGuard],
            children: [{ path: 'dashboard', component: PaginaVaziaComponent }],
          },
        ]),
        {
          provide: AuthService,
          useValue: {
            autenticado: computed(() => autenticado()),
            role: computed(() => role()),
            trocaSenhaObrigatoria: computed(() => trocaSenhaObrigatoria()),
          },
        },
      ],
    });
    router = TestBed.inject(Router);
  });

  async function navegar(url: string): Promise<string> {
    await router.navigateByUrl(url);
    return router.url;
  }

  it('aluno com troca pendente vai do portal para a tela de troca, e ela abre', async () => {
    trocaSenhaObrigatoria.set(true);

    expect(await navegar('/aluno/dashboard')).toBe('/trocar-senha');
    expect(await navegar('/trocar-senha')).toBe('/trocar-senha');
  });

  it('coordenador com troca pendente vai do portal para a tela de troca', async () => {
    role.set(Role.ROLE_COORDENADOR);
    trocaSenhaObrigatoria.set(true);

    expect(await navegar('/coordenacao/dashboard')).toBe('/trocar-senha');
  });

  it('sem troca pendente, a tela de troca devolve ao início do perfil', async () => {
    expect(await navegar('/trocar-senha')).toBe('/aluno/dashboard');

    role.set(Role.ROLE_COORDENADOR);
    expect(await navegar('/trocar-senha')).toBe('/coordenacao/dashboard');
  });

  it('sem troca pendente, o portal abre normalmente', async () => {
    expect(await navegar('/aluno/dashboard')).toBe('/aluno/dashboard');
  });

  it('sem sessão válida, a tela de troca leva ao login do perfil mesmo com a flag ligada', async () => {
    autenticado.set(false);
    trocaSenhaObrigatoria.set(true);
    expect(await navegar('/trocar-senha')).toBe('/login');

    role.set(Role.ROLE_COORDENADOR);
    expect(await navegar('/trocar-senha')).toBe('/coordenacao/login');
  });

  it('as telas de login nunca são bloqueadas pela troca pendente', async () => {
    trocaSenhaObrigatoria.set(true);

    expect(await navegar('/login')).toBe('/login');
    expect(await navegar('/coordenacao/login')).toBe('/coordenacao/login');
  });

  it('role trocada continua indo para acesso negado antes da checagem da troca', async () => {
    trocaSenhaObrigatoria.set(true);

    expect(await navegar('/coordenacao/dashboard')).toBe('/acesso-negado');
  });

  it('depois da troca concluída, o portal volta a abrir', async () => {
    trocaSenhaObrigatoria.set(true);
    expect(await navegar('/aluno/dashboard')).toBe('/trocar-senha');

    trocaSenhaObrigatoria.set(false);
    expect(await navegar('/aluno/dashboard')).toBe('/aluno/dashboard');
  });
});
