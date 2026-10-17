import { HttpContextToken, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';

import { ProblemDetail } from '../models/problem-detail';
import { NotificationService } from '../services/notification.service';
import { SessaoService } from '../services/sessao.service';

/** Requisições em segundo plano (ex.: polling) não exibem toast de erro; a sessão expirada continua sendo tratada. */
export const SILENCIAR_TOAST_ERRO = new HttpContextToken<boolean>(() => false);

export const errorInterceptor: HttpInterceptorFn = (req, next) => {
  const notification = inject(NotificationService);
  const sessaoService = inject(SessaoService);

  return next(req).pipe(
    catchError((error: HttpErrorResponse) => {
      if (req.url.includes('/auth/login')) {
        return throwError(() => error);
      }

      const problem = error.error as ProblemDetail | undefined;
      const mensagemBase = problem?.detail ?? 'Ocorreu um erro inesperado. Tente novamente.';

      if (error.status === 401) {
        sessaoService.expirar();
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
