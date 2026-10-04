import { DOCUMENT, DatePipe } from '@angular/common';
import { Component, DestroyRef, ElementRef, HostListener, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router } from '@angular/router';
import { EMPTY, catchError, filter, fromEvent, merge, switchMap, timer } from 'rxjs';

import { NotificacaoResponse } from '../../../core/models/dto';
import { AuthService } from '../../../core/services/auth.service';
import { NotificacoesAlunoService } from '../../../core/services/notificacoes-aluno.service';

export const INTERVALO_POLLING_NOTIFICACOES_MS = 30_000;

@Component({
  selector: 'app-sino-notificacoes',
  standalone: true,
  imports: [DatePipe],
  template: `
    <div class="relative">
      <button
        type="button"
        class="relative rounded-full p-2 text-slate-500 transition-colors hover:bg-slate-100 hover:text-blue-600"
        [attr.aria-label]="rotuloBotao()"
        [attr.aria-expanded]="aberto()"
        (click)="alternar()"
      >
        <svg class="h-5 w-5" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
          <path
            stroke-linecap="round"
            stroke-linejoin="round"
            d="M14.857 17.082a23.848 23.848 0 0 0 5.454-1.31A8.967 8.967 0 0 1 18 9.75V9A6 6 0 0 0 6 9v.75a8.967 8.967 0 0 1-2.312 6.022c1.733.64 3.56 1.085 5.455 1.31m5.714 0a24.255 24.255 0 0 1-5.714 0m5.714 0a3 3 0 1 1-5.714 0"
          />
        </svg>
        @if (notificacoes.naoLidas() > 0) {
          <span
            data-testid="badge-nao-lidas"
            class="absolute -right-0.5 -top-0.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-red-600 px-1 text-[10px] font-semibold text-white"
          >
            {{ badge() }}
          </span>
        }
      </button>

      @if (aberto()) {
        <div class="absolute right-0 z-20 mt-2 w-80 overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-xl">
          <div class="flex items-center justify-between border-b border-slate-100 px-4 py-3">
            <span class="text-sm font-semibold text-slate-800">Notificações</span>
            @if (notificacoes.naoLidas() > 0) {
              <button
                type="button"
                data-testid="marcar-todas"
                class="text-xs font-medium text-blue-600 hover:text-blue-700"
                (click)="marcarTodasComoLidas()"
              >
                Marcar todas como lidas
              </button>
            }
          </div>

          @if (carregando()) {
            <p class="px-4 py-6 text-center text-sm text-slate-500">Carregando...</p>
          } @else if (notificacoes.recentes().length === 0) {
            <p class="px-4 py-6 text-center text-sm text-slate-500">Nenhuma notificação.</p>
          } @else {
            <ul class="max-h-96 divide-y divide-slate-100 overflow-y-auto">
              @for (notificacao of notificacoes.recentes(); track notificacao.id) {
                <li>
                  <button
                    type="button"
                    data-testid="item-notificacao"
                    class="flex w-full gap-3 px-4 py-3 text-left transition-colors hover:bg-slate-50"
                    [class.bg-blue-50]="!notificacao.lida"
                    (click)="abrir(notificacao)"
                  >
                    <span
                      class="mt-1.5 h-2 w-2 shrink-0 rounded-full"
                      [class.bg-blue-600]="!notificacao.lida"
                      [class.bg-transparent]="notificacao.lida"
                    ></span>
                    <span class="min-w-0">
                      <span class="block text-sm font-medium text-slate-800">{{ notificacao.titulo }}</span>
                      <span class="mt-0.5 block text-xs text-slate-600">{{ notificacao.mensagem }}</span>
                      <span class="mt-1 block text-[11px] text-slate-400">
                        {{ notificacao.dataCriacao | date: 'dd/MM/yyyy HH:mm' }}
                      </span>
                    </span>
                  </button>
                </li>
              }
            </ul>
          }
        </div>
      }
    </div>
  `,
})
export class SinoNotificacoesComponent implements OnInit {
  protected readonly notificacoes = inject(NotificacoesAlunoService);
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);
  private readonly elementRef = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly destroyRef = inject(DestroyRef);
  private readonly documento = inject(DOCUMENT);

  protected readonly aberto = signal(false);
  protected readonly carregando = signal(false);
  protected readonly badge = computed(() => (this.notificacoes.naoLidas() > 9 ? '9+' : String(this.notificacoes.naoLidas())));
  protected readonly rotuloBotao = computed(() => {
    const total = this.notificacoes.naoLidas();
    return total > 0 ? `Notificações (${total} não lidas)` : 'Notificações';
  });

  ngOnInit(): void {
    merge(timer(0, INTERVALO_POLLING_NOTIFICACOES_MS), fromEvent(this.documento, 'visibilitychange'))
      .pipe(
        filter(() => this.authService.autenticado() && !this.documento.hidden),
        switchMap(() => this.notificacoes.atualizarContagem().pipe(catchError(() => EMPTY))),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe();

    this.destroyRef.onDestroy(() => this.notificacoes.limpar());
  }

  alternar(): void {
    if (this.aberto()) {
      this.aberto.set(false);
      return;
    }
    this.aberto.set(true);
    this.carregando.set(true);
    this.notificacoes.carregarRecentes().subscribe({
      next: () => this.carregando.set(false),
      error: () => this.carregando.set(false),
    });
  }

  abrir(notificacao: NotificacaoResponse): void {
    this.aberto.set(false);
    if (!notificacao.lida) {
      this.notificacoes.marcarComoLida(notificacao.id).subscribe();
    }
    this.router.navigate(['/aluno/historico']);
  }

  marcarTodasComoLidas(): void {
    this.notificacoes.marcarTodasComoLidas().subscribe();
  }

  @HostListener('document:click', ['$event'])
  fecharAoClicarFora(evento: MouseEvent): void {
    if (this.aberto() && !this.elementRef.nativeElement.contains(evento.target as Node)) {
      this.aberto.set(false);
    }
  }

  @HostListener('document:keydown.escape')
  fecharComEsc(): void {
    this.aberto.set(false);
  }
}
