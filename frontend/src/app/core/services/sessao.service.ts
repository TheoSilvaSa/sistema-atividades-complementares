import { DOCUMENT } from '@angular/common';
import { DestroyRef, Injectable, NgZone, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router } from '@angular/router';
import { filter, fromEvent } from 'rxjs';

import { Role } from '../models/enums';
import { CODIGO_CONTA_INATIVA, CODIGO_SESSAO_EXPIRADA } from '../models/problem-detail';
import { AuthService } from './auth.service';
import { NotificationService } from './notification.service';

export const MENSAGEM_SESSAO_EXPIRADA = 'Sua sessão expirou. Faça login novamente.';
export const MENSAGEM_SESSAO_INVALIDADA = 'Sua sessão foi encerrada porque a senha foi alterada. Faça login novamente.';
export const MENSAGEM_CONTA_INATIVA = 'Sua conta foi desativada. Procure a coordenação.';
export const ROTA_TROCA_SENHA = '/trocar-senha';

/** 401 com código próprio: a mensagem aparece na tela de login, no lugar do toast genérico. */
const AVISOS_POR_CODIGO: Readonly<Record<string, string>> = {
  [CODIGO_CONTA_INATIVA]: MENSAGEM_CONTA_INATIVA,
  [CODIGO_SESSAO_EXPIRADA]: MENSAGEM_SESSAO_INVALIDADA,
};

/** Limite do setTimeout (cerca de 24,8 dias); prazos maiores são reagendados ao disparar. */
const ATRASO_MAXIMO_MS = 2_147_483_647;

/**
 * Encerra a sessão quando o token expira, seja pelo relógio (exp do JWT) ou por um 401 do back-end.
 * Confere o prazo a cada navegação e quando a aba volta a ficar visível, porque o navegador atrasa
 * os timers de abas em segundo plano.
 */
@Injectable({ providedIn: 'root' })
export class SessaoService {
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);
  private readonly notification = inject(NotificationService);
  private readonly ngZone = inject(NgZone);
  private readonly documento = inject(DOCUMENT);

  private timer: ReturnType<typeof setTimeout> | null = null;
  private avisoLogin: string | null = null;

  constructor() {
    this.router.events
      .pipe(
        filter((evento) => evento instanceof NavigationEnd),
        takeUntilDestroyed(),
      )
      .subscribe(() => this.verificar());

    fromEvent(this.documento, 'visibilitychange')
      .pipe(
        filter(() => !this.documento.hidden),
        takeUntilDestroyed(),
      )
      .subscribe(() => this.verificar());

    inject(DestroyRef).onDestroy(() => this.cancelarTimer());
  }

  /** Com o código de um 401 conhecido, o aviso fica para a tela de login; sem ele, vale o toast de sessão expirada. */
  expirar(codigo?: string): void {
    this.cancelarTimer();
    if (this.authService.getToken() === null) {
      return;
    }
    const rotaLogin = rotaDeLogin(this.authService.role(), this.router.url);
    const aviso = codigo !== undefined ? AVISOS_POR_CODIGO[codigo] : undefined;
    this.authService.logout();
    if (aviso !== undefined) {
      this.avisoLogin = aviso;
    } else {
      this.notification.erro(MENSAGEM_SESSAO_EXPIRADA);
    }
    this.router.navigate([rotaLogin]);
  }

  /** Lido uma única vez pela tela de login: depois de exibido, o aviso não volta. */
  consumirAvisoLogin(): string | null {
    const aviso = this.avisoLogin;
    this.avisoLogin = null;
    return aviso;
  }

  /** 403 de senha provisória pendente: leva à tela de troca, sem toast e sem encerrar a sessão. */
  exigirTrocaSenha(): void {
    if (this.authService.getToken() === null) {
      return;
    }
    this.authService.exigirTrocaSenha();
    if (!this.router.url.startsWith(ROTA_TROCA_SENHA)) {
      this.router.navigate([ROTA_TROCA_SENHA]);
    }
  }

  private verificar(): void {
    this.cancelarTimer();
    const sessao = this.authService.usuarioAtual();
    if (sessao === null) {
      return;
    }
    const restante = sessao.expiraEm - Date.now();
    if (restante <= 0) {
      this.expirar();
      return;
    }
    this.ngZone.runOutsideAngular(() => {
      this.timer = setTimeout(() => this.ngZone.run(() => this.verificar()), Math.min(restante, ATRASO_MAXIMO_MS));
    });
  }

  private cancelarTimer(): void {
    if (this.timer !== null) {
      clearTimeout(this.timer);
      this.timer = null;
    }
  }
}

export function rotaDeLogin(role: Role | null, urlAtual: string): string {
  const eraCoordenacao = role !== null ? role === Role.ROLE_COORDENADOR : urlAtual.startsWith('/coordenacao');
  return eraCoordenacao ? '/coordenacao/login' : '/login';
}

export function rotaInicial(role: Role | null): string {
  return role === Role.ROLE_COORDENADOR ? '/coordenacao/dashboard' : '/aluno/dashboard';
}
