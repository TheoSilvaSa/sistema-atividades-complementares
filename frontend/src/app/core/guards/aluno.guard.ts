import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';

import { Role } from '../models/enums';
import { AuthService } from '../services/auth.service';
import { ROTA_TROCA_SENHA } from '../services/sessao.service';

export const alunoGuard: CanActivateFn = () => {
  const authService = inject(AuthService);
  const router = inject(Router);

  if (!authService.autenticado()) {
    return router.createUrlTree(['/login']);
  }

  if (authService.role() !== Role.ROLE_ALUNO) {
    return router.createUrlTree(['/acesso-negado']);
  }

  if (authService.trocaSenhaObrigatoria()) {
    return router.createUrlTree([ROTA_TROCA_SENHA]);
  }

  return true;
};
