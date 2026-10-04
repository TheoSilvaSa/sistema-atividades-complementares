import { HttpContextToken, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';

import { Role } from '../models/enums';
import { ProblemDetail } from '../models/problem-detail';
import { AuthService } from '../services/auth.service';
import { NotificationService } from '../services/notification.service';

/** Requisições em segundo plano (ex.: polling) não exibem toast de erro; a sessão expirada continua sendo tratada. */
export const SILENCIAR_TOAST_ERRO = new HttpContextToken<boolean>(() => false);

export const errorInterceptor: HttpInterceptorFn = (req, next) => {
  const notification = inject(NotificationService);
  const authService = inject(AuthService);
  const router = inject(Router);

  return next(req).pipe(
    catchError((error: HttpErrorResponse) => {
      if (req.url.includes('/auth/login')) {
        return throwError(() => error);
      }

      const problem = error.error as ProblemDetail | undefined;
      const mensagemBase = problem?.detail ?? 'Ocorreu um erro inesperado. Tente novamente.';

      if (error.status === 401) {
        if (authService.getToken() !== null) {
          const rotaLogin = rotaDeLogin(authService.role(), router.url);
          authService.logout();
          notification.erro('Sua sessão expirou. Faça login novamente.');
          router.navigate([rotaLogin]);
        }
      } else if (!req.context.get(SILENCIAR_TOAST_ERRO)) {
        if (problem?.errors && Object.keys(problem.errors).length > 0) {
          const detalhes = Object.values(problem.errors).join(' ');
          notification.erro(`${mensagemBase} ${detalhes}`.trim());
        } else {
          notification.erro(mensagemBase);
        }
      }

      return throwError(() => error);
    }),
  );
};

function rotaDeLogin(role: Role | null, urlAtual: string): string {
  const eraCoordenacao = role !== null ? role === Role.ROLE_COORDENADOR : urlAtual.startsWith('/coordenacao');
  return eraCoordenacao ? '/coordenacao/login' : '/login';
}
