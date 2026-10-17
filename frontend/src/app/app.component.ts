import { Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';

import { SessaoService } from './core/services/sessao.service';
import { ToastComponent } from './shared/components/toast/toast.component';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [RouterOutlet, ToastComponent],
  template: `
    <app-toast />
    <router-outlet />
  `,
})
export class AppComponent {
  constructor() {
    inject(SessaoService);
  }
}
