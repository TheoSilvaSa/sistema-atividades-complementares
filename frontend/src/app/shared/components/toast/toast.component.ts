import { Component, inject } from '@angular/core';

import { NotificationService } from '../../../core/services/notification.service';

@Component({
  selector: 'app-toast',
  standalone: true,
  template: `
    <div class="fixed top-4 right-4 z-50 flex w-80 flex-col gap-2">
      @for (n of notificationService.notificacoes(); track n.id) {
        <div
          class="flex items-start justify-between gap-3 rounded-lg px-4 py-3 text-sm font-medium text-white shadow-lg"
          [class.bg-emerald-600]="n.tipo === 'sucesso'"
          [class.bg-red-600]="n.tipo === 'erro'"
          [class.bg-slate-700]="n.tipo === 'info'"
        >
          <span>{{ n.mensagem }}</span>
          <button type="button" class="opacity-80 transition-opacity hover:opacity-100" (click)="notificationService.remover(n.id)">
            ✕
          </button>
        </div>
      }
    </div>
  `,
})
export class ToastComponent {
  protected readonly notificationService = inject(NotificationService);
}
