import { provideHttpClient } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { AppComponent } from './app.component';
import { NotificationService } from './core/services/notification.service';

describe('AppComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AppComponent],
      providers: [provideRouter([]), provideHttpClient()],
    }).compileComponents();
  });

  it('should create the app', () => {
    const fixture = TestBed.createComponent(AppComponent);
    const app = fixture.componentInstance;
    expect(app).toBeTruthy();
  });

  it('exibe os toasts fora dos layouts, inclusive nas telas de login', () => {
    const fixture = TestBed.createComponent(AppComponent);
    TestBed.inject(NotificationService).erro('Sua sessão expirou. Faça login novamente.');
    fixture.detectChanges();

    const elemento: HTMLElement = fixture.nativeElement;
    expect(elemento.querySelectorAll('app-toast').length).toBe(1);
    expect(elemento.textContent).toContain('Sua sessão expirou. Faça login novamente.');
  });
});
