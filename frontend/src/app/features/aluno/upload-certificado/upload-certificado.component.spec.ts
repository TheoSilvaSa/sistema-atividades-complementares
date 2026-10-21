import { HttpErrorResponse, HttpEvent, HttpEventType, HttpResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { Subject, of } from 'rxjs';

import { CertificadoService } from '../../../core/services/certificado.service';
import { NotificacoesAlunoService } from '../../../core/services/notificacoes-aluno.service';
import { NotificationService } from '../../../core/services/notification.service';
import { ProtocoloResponse } from '../../../core/models/dto';
import { UploadCertificadoComponent } from './upload-certificado.component';

const MENSAGEM_ANALISE = 'Analisando o certificado com IA... isso pode levar até 1 minuto.';

describe('UploadCertificadoComponent', () => {
  let fixture: ComponentFixture<UploadCertificadoComponent>;
  let certificadoService: jasmine.SpyObj<CertificadoService>;
  let notification: jasmine.SpyObj<NotificationService>;
  let router: jasmine.SpyObj<Router>;
  let eventos: Subject<HttpEvent<ProtocoloResponse>>;

  beforeEach(() => {
    certificadoService = jasmine.createSpyObj<CertificadoService>('CertificadoService', ['listarCategoriasAtivas', 'enviar']);
    certificadoService.listarCategoriasAtivas.and.returnValue(of([]));
    certificadoService.enviar.and.callFake(() => {
      eventos = new Subject<HttpEvent<ProtocoloResponse>>();
      return eventos;
    });
    notification = jasmine.createSpyObj<NotificationService>('NotificationService', ['sucesso']);
    router = jasmine.createSpyObj<Router>('Router', ['navigate']);

    TestBed.configureTestingModule({
      imports: [UploadCertificadoComponent],
      providers: [
        { provide: CertificadoService, useValue: certificadoService },
        { provide: NotificationService, useValue: notification },
        { provide: NotificacoesAlunoService, useValue: jasmine.createSpyObj('NotificacoesAlunoService', ['sincronizarContagem']) },
        { provide: Router, useValue: router },
      ],
    });
    fixture = TestBed.createComponent(UploadCertificadoComponent);
    fixture.detectChanges();

    const componente = fixture.componentInstance;
    componente['categoriaId'] = 1;
    componente['arquivoSelecionado'].set(new File(['conteudo'], 'certificado.pdf', { type: 'application/pdf' }));
    fixture.detectChanges();
  });

  function dialogo(): HTMLElement | null {
    return fixture.nativeElement.querySelector('[role="dialog"]');
  }

  function clicarEnviar(): void {
    fixture.nativeElement.querySelector('[data-testid="botao-enviar"]').click();
    fixture.detectChanges();
  }

  function progresso(loaded: number): void {
    eventos.next({ type: HttpEventType.UploadProgress, loaded, total: 100 });
    fixture.detectChanges();
  }

  it('abre a janela ao iniciar o envio e mostra o percentual do upload', () => {
    expect(dialogo()).toBeNull();

    clicarEnviar();
    expect(dialogo()).not.toBeNull();
    expect(dialogo()!.getAttribute('aria-busy')).toBe('true');
    expect(dialogo()!.textContent).toContain('Enviando arquivo... 0%');

    progresso(40);
    expect(dialogo()!.textContent).toContain('Enviando arquivo... 40%');
  });

  it('mostra a mensagem da análise quando o upload chega a 100%', () => {
    clicarEnviar();
    progresso(100);

    expect(dialogo()!.textContent).toContain(MENSAGEM_ANALISE);
    expect(dialogo()!.textContent).not.toContain('%');
  });

  it('fecha a janela no sucesso e segue para o histórico', () => {
    clicarEnviar();
    progresso(100);

    eventos.next(new HttpResponse<ProtocoloResponse>({ status: 201 }));
    fixture.detectChanges();

    expect(dialogo()).toBeNull();
    expect(notification.sucesso).toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledWith(['/aluno/historico']);
  });

  it('fecha a janela no erro sem navegar', () => {
    clicarEnviar();
    progresso(100);

    eventos.error(new HttpErrorResponse({ status: 500 }));
    fixture.detectChanges();

    expect(dialogo()).toBeNull();
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('após um erro, o envio seguinte recomeça em "Enviando arquivo... 0%"', () => {
    clicarEnviar();
    progresso(100);
    eventos.error(new HttpErrorResponse({ status: 500 }));
    fixture.detectChanges();

    clicarEnviar();

    expect(dialogo()!.textContent).toContain('Enviando arquivo... 0%');
    expect(dialogo()!.textContent).not.toContain(MENSAGEM_ANALISE);
  });
});
