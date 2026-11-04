import { HttpContextToken, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Observable, catchError, from, switchMap, throwError } from 'rxjs';

import { CODIGO_TROCA_SENHA_OBRIGATORIA, ProblemDetail } from '../models/problem-detail';
import { NotificationService } from '../services/notification.service';
import { SessaoService } from '../services/sessao.service';

/** Requisições em segundo plano (ex.: polling) não exibem toast de erro; a sessão expirada continua sendo tratada. */
export const SILENCIAR_TOAST_ERRO = new HttpContextToken<boolean>(() => false);

/** Códigos de ProblemDetail que a própria tela exibe: só eles deixam de gerar toast; os demais erros seguem o fluxo normal. */
export const CODIGOS_TRATADOS_PELA_TELA = new HttpContextToken<readonly string[]>(() => []);

export const errorInterceptor: HttpInterceptorFn = (req, next) => {
  const notification = inject(NotificationService);
  const sessaoService = inject(SessaoService);

  const tratar = (error: HttpErrorResponse, problem: ProblemDetail | undefined): Observable<never> => {
    const mensagemBase = problem?.detail ?? 'Ocorreu um erro inesperado. Tente novamente.';

    if (error.status === 403 && problem?.codigo === CODIGO_TROCA_SENHA_OBRIGATORIA) {
      sessaoService.exigirTrocaSenha();
    } else if (error.status === 401) {
      sessaoService.expirar(problem?.codigo);
    } else if (!req.context.get(SILENCIAR_TOAST_ERRO) && !req.context.get(CODIGOS_TRATADOS_PELA_TELA).includes(problem?.codigo ?? '')) {
      if (problem?.errors && Object.keys(problem.errors).length > 0) {
        const detalhes = Object.values(problem.errors).join(' ');
        notification.erro(`${mensagemBase} ${detalhes}`.trim());
      } else {
        notification.erro(mensagemBase);
      }
    }

    return throwError(() => error);
  };

  return next(req).pipe(
    catchError((error: HttpErrorResponse) => {
      if (req.url.includes('/auth/login')) {
        return throwError(() => error);
      }
      if ((error.status === 401 || error.status === 403) && error.error instanceof Blob) {
        return from(lerProblemDetail(error.error)).pipe(switchMap((problem) => tratar(error, problem)));
      }
      return tratar(error, error.error as ProblemDetail | undefined);
    }),
  );
};

/**
 * Downloads (responseType blob) recebem o ProblemDetail como Blob; sem ler o corpo, o código do 403 de troca de senha
 * e o do 401 de sessão invalidada passariam despercebidos.
 */
async function lerProblemDetail(corpo: Blob): Promise<ProblemDetail | undefined> {
  try {
    return JSON.parse(await corpo.text()) as ProblemDetail;
  } catch {
    return undefined;
  }
}
