import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';

import { AuthService } from '../services/auth.service';
import { rotaDeLogin, rotaInicial } from '../services/sessao.service';

/** A tela de troca obrigatória só abre com sessão válida e troca pendente; nos dois outros casos ela redireciona e nunca volta para cá. */
export const trocaSenhaGuard: CanActivateFn = () => {
  const authService = inject(AuthService);
  const router = inject(Router);

  if (!authService.autenticado()) {
    return router.createUrlTree([rotaDeLogin(authService.role(), router.url)]);
  }

  if (!authService.trocaSenhaObrigatoria()) {
    return router.createUrlTree([rotaInicial(authService.role())]);
  }

  return true;
};
