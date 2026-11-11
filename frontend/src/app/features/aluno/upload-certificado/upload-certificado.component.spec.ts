import { HttpErrorResponse, HttpEvent, HttpEventType, HttpResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { Subject, of } from 'rxjs';

import { CertificadoService } from '../../../core/services/certificado.service';
import { NotificacoesAlunoService } from '../../../core/services/notificacoes-aluno.service';
import { CategoriaResponse, ProtocoloResponse } from '../../../core/models/dto';
import { MENSAGEM_ENVIO_CONCLUIDO } from './envio-concluido-modal.component';
import { UploadCertificadoComponent } from './upload-certificado.component';

const MENSAGEM_ANALISE = 'Analisando o certificado com IA... isso pode levar até 1 minuto.';
const CATEGORIA = { id: 1, nome: 'Monitoria Acadêmica' } as CategoriaResponse;

describe('UploadCertificadoComponent', () => {
  let fixture: ComponentFixture<UploadCertificadoComponent>;
  let certificadoService: jasmine.SpyObj<CertificadoService>;
  let notificacoesAluno: jasmine.SpyObj<NotificacoesAlunoService>;
  let router: jasmine.SpyObj<Router>;
  let eventos: Subject<HttpEvent<ProtocoloResponse>>;

  beforeEach(async () => {
    certificadoService = jasmine.createSpyObj<CertificadoService>('CertificadoService', ['listarCategoriasAtivas', 'enviar']);
    certificadoService.listarCategoriasAtivas.and.returnValue(of([CATEGORIA]));
    certificadoService.enviar.and.callFake(() => {
      eventos = new Subject<HttpEvent<ProtocoloResponse>>();
      return eventos;
    });
    notificacoesAluno = jasmine.createSpyObj<NotificacoesAlunoService>('NotificacoesAlunoService', ['sincronizarContagem']);
    router = jasmine.createSpyObj<Router>('Router', ['navigate']);

    TestBed.configureTestingModule({
      imports: [UploadCertificadoComponent],
      providers: [
        { provide: CertificadoService, useValue: certificadoService },
        { provide: NotificacoesAlunoService, useValue: notificacoesAluno },
        { provide: Router, useValue: router },
      ],
    });
    fixture = TestBed.createComponent(UploadCertificadoComponent);
    document.body.appendChild(fixture.nativeElement);
    fixture.detectChanges();

    await preencherFormulario('certificado.pdf');
  });

  afterEach(() => fixture.nativeElement.remove());

  function elemento<T extends HTMLElement = HTMLElement>(seletor: string): T {
    return fixture.nativeElement.querySelector(seletor);
  }

  function overlay(): HTMLElement | null {
    return elemento('[data-testid="overlay-carregamento"]');
  }

  function modalConcluido(): HTMLElement | null {
    return elemento('[data-testid="envio-concluido"]');
  }

  function inputArquivo(): HTMLInputElement {
    return elemento<HTMLInputElement>('#arquivo');
  }

  function gatilhoCategoria(): HTMLButtonElement {
    return elemento<HTMLButtonElement>('button#categoria');
  }

  function botaoEnviar(): HTMLButtonElement {
    return elemento<HTMLButtonElement>('[data-testid="botao-enviar"]');
  }

  async function preencherFormulario(nomeArquivo: string): Promise<void> {
    const transferencia = new DataTransfer();
    transferencia.items.add(new File(['conteudo'], nomeArquivo, { type: 'application/pdf' }));
    inputArquivo().files = transferencia.files;
    inputArquivo().dispatchEvent(new Event('change'));

    fixture.componentInstance['categoriaId'] = CATEGORIA.id;
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  function clicarEnviar(): void {
    botaoEnviar().click();
    fixture.detectChanges();
  }

  function progresso(loaded: number): void {
    eventos.next({ type: HttpEventType.UploadProgress, loaded, total: 100 });
    fixture.detectChanges();
  }

  function concluirEnvio(): void {
    clicarEnviar();
    progresso(100);
    eventos.next(new HttpResponse<ProtocoloResponse>({ status: 201 }));
    eventos.complete();
    fixture.detectChanges();
  }

  async function aguardarRenderizacao(): Promise<void> {
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  it('abre a janela ao iniciar o envio e mostra o percentual do upload', () => {
    expect(overlay()).toBeNull();

    clicarEnviar();
    expect(overlay()).not.toBeNull();
    expect(overlay()!.querySelector('[role="dialog"]')!.getAttribute('aria-busy')).toBe('true');
    expect(overlay()!.textContent).toContain('Enviando arquivo... 0%');

    progresso(40);
    expect(overlay()!.textContent).toContain('Enviando arquivo... 40%');
  });

  it('mostra a mensagem da análise quando o upload chega a 100%', () => {
    clicarEnviar();
    progresso(100);

    expect(overlay()!.textContent).toContain(MENSAGEM_ANALISE);
    expect(overlay()!.textContent).not.toContain('%');
  });

  it('no sucesso, troca a janela de análise pela de envio concluído, sem navegar', () => {
    concluirEnvio();

    expect(overlay()).toBeNull();
    expect(modalConcluido()).not.toBeNull();
    expect(modalConcluido()!.textContent).toContain(MENSAGEM_ENVIO_CONCLUIDO);
    expect(notificacoesAluno.sincronizarContagem).toHaveBeenCalled();
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('dá o foco a "Enviar outro certificado" ao concluir, com o foco no botão Enviar ao iniciar', () => {
    botaoEnviar().focus();
    concluirEnvio();

    expect(document.activeElement).toBe(elemento('[data-testid="botao-enviar-outro"]'));
  });

  it('dá o foco a "Enviar outro certificado" ao concluir, sem elemento focado ao iniciar', () => {
    (document.activeElement as HTMLElement | null)?.blur();
    expect(document.activeElement).toBe(document.body);

    concluirEnvio();

    expect(document.activeElement).toBe(elemento('[data-testid="botao-enviar-outro"]'));
  });

  it('"Ver histórico" navega para o histórico', () => {
    concluirEnvio();

    elemento('[data-testid="botao-ver-historico"]').click();

    expect(router.navigate).toHaveBeenCalledWith(['/aluno/historico']);
  });

  it('"Enviar outro certificado" fecha a janela e limpa o formulário', async () => {
    concluirEnvio();
    fixture.componentInstance['erroArquivo'].set('Erro anterior');

    elemento('[data-testid="botao-enviar-outro"]').click();
    await aguardarRenderizacao();

    expect(modalConcluido()).toBeNull();
    expect(inputArquivo().value).toBe('');
    expect(inputArquivo().files!.length).toBe(0);
    expect(fixture.nativeElement.textContent).not.toContain('Selecionado:');
    expect(fixture.nativeElement.textContent).not.toContain('Erro anterior');
    expect(elemento('.bg-blue-600.transition-all')).toBeNull();
    expect(gatilhoCategoria().textContent).toContain('Selecione uma categoria');
    expect(fixture.componentInstance['categoriaId']).toBeNull();
    expect(botaoEnviar().disabled).toBeTrue();
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('"Enviar outro certificado" leva o foco ao campo de categoria', async () => {
    concluirEnvio();

    elemento('[data-testid="botao-enviar-outro"]').click();
    await aguardarRenderizacao();

    expect(document.activeElement).toBe(gatilhoCategoria());
  });

  it('Esc na janela de envio concluído equivale a "Enviar outro certificado"', async () => {
    concluirEnvio();

    document.activeElement!.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    await aguardarRenderizacao();

    expect(modalConcluido()).toBeNull();
    expect(inputArquivo().files!.length).toBe(0);
    expect(fixture.componentInstance['categoriaId']).toBeNull();
    expect(document.activeElement).toBe(gatilhoCategoria());
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('depois de "Enviar outro", um novo envio recomeça do zero', async () => {
    concluirEnvio();
    elemento('[data-testid="botao-enviar-outro"]').click();
    await aguardarRenderizacao();

    await preencherFormulario('outro.pdf');
    clicarEnviar();

    expect(certificadoService.enviar).toHaveBeenCalledTimes(2);
    expect(certificadoService.enviar.calls.mostRecent().args[0].name).toBe('outro.pdf');
    expect(overlay()!.textContent).toContain('Enviando arquivo... 0%');
    expect(modalConcluido()).toBeNull();
  });

  it('no erro, fecha a janela de análise sem abrir a de sucesso e mantém o formulário', () => {
    clicarEnviar();
    progresso(100);

    eventos.error(new HttpErrorResponse({ status: 500 }));
    fixture.detectChanges();

    expect(overlay()).toBeNull();
    expect(modalConcluido()).toBeNull();
    expect(router.navigate).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Selecionado: certificado.pdf');
    expect(gatilhoCategoria().textContent).toContain(CATEGORIA.nome);
    expect(botaoEnviar().disabled).toBeFalse();
  });

  it('após um erro, o envio seguinte recomeça em "Enviando arquivo... 0%"', () => {
    clicarEnviar();
    progresso(100);
    eventos.error(new HttpErrorResponse({ status: 500 }));
    fixture.detectChanges();

    clicarEnviar();

    expect(overlay()!.textContent).toContain('Enviando arquivo... 0%');
    expect(overlay()!.textContent).not.toContain(MENSAGEM_ANALISE);
  });

  it('ao sair da tela durante o envio, cancela a inscrição e ignora a resposta', () => {
    clicarEnviar();
    progresso(100);

    fixture.destroy();

    expect(eventos.observed).toBeFalse();
    eventos.next(new HttpResponse<ProtocoloResponse>({ status: 201 }));
    expect(notificacoesAluno.sincronizarContagem).not.toHaveBeenCalled();
    expect(router.navigate).not.toHaveBeenCalled();
  });
});
