import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { Subject, of, throwError } from 'rxjs';

import { TokenResponse } from '../../../core/models/dto';
import { NotificationService } from '../../../core/services/notification.service';
import { UsuarioService } from '../../../core/services/usuario.service';
import { AjustesComponent } from './ajustes.component';

const RESPOSTA_TROCA: TokenResponse = {
  accessToken: 'token-novo',
  tokenType: 'Bearer',
  expiresInMs: 3_600_000,
  trocaSenhaObrigatoria: false,
};

describe('AjustesComponent', () => {
  let fixture: ComponentFixture<AjustesComponent>;
  let usuarioService: jasmine.SpyObj<UsuarioService>;
  let notification: jasmine.SpyObj<NotificationService>;

  beforeEach(async () => {
    usuarioService = jasmine.createSpyObj<UsuarioService>('UsuarioService', ['alterarSenha']);
    usuarioService.alterarSenha.and.returnValue(of(RESPOSTA_TROCA));
    notification = jasmine.createSpyObj<NotificationService>('NotificationService', ['sucesso', 'erro']);

    TestBed.configureTestingModule({
      imports: [AjustesComponent],
      providers: [
        { provide: UsuarioService, useValue: usuarioService },
        { provide: NotificationService, useValue: notification },
      ],
    });
    fixture = TestBed.createComponent(AjustesComponent);
    fixture.detectChanges();
    await fixture.whenStable();
  });

  function campo(id: string): HTMLInputElement {
    return fixture.debugElement.query(By.css(`#${id}`)).nativeElement;
  }

  function preencher(senhaAtual: string, novaSenha: string, confirmacao: string): void {
    for (const [id, valor] of [
      ['senhaAtual', senhaAtual],
      ['novaSenha', novaSenha],
      ['confirmacao', confirmacao],
    ]) {
      campo(id).value = valor;
      campo(id).dispatchEvent(new Event('input'));
    }
    fixture.detectChanges();
  }

  function enviar(): void {
    fixture.debugElement.query(By.css('form')).triggerEventHandler('ngSubmit');
    fixture.detectChanges();
  }

  function erroDoCampo(id: string): string | null {
    return fixture.debugElement.query(By.css(`#erro-${id}`))?.nativeElement.textContent.trim() ?? null;
  }

  function erroServidor(): string | null {
    return fixture.debugElement.query(By.css('[data-testid="erro-servidor"]'))?.nativeElement.textContent.trim() ?? null;
  }

  function http(status: number, corpo: object): HttpErrorResponse {
    return new HttpErrorResponse({ status, error: { status, ...corpo } });
  }

  it('exige os três campos sem chamar o back-end', () => {
    enviar();

    expect(erroDoCampo('senhaAtual')).toBe('Informe a senha atual.');
    expect(erroDoCampo('novaSenha')).toBe('Informe a nova senha.');
    expect(campo('senhaAtual').getAttribute('aria-invalid')).toBe('true');
    expect(usuarioService.alterarSenha).not.toHaveBeenCalled();
  });

  it('recusa nova senha com menos de 8 caracteres', () => {
    preencher('antiga', 'abc1234', 'abc1234');
    enviar();

    expect(erroDoCampo('novaSenha')).toBe('A nova senha deve ter entre 8 e 72 caracteres.');
    expect(usuarioService.alterarSenha).not.toHaveBeenCalled();
  });

  it('recusa nova senha sem letras ou sem números', () => {
    preencher('antiga', 'somenteletras', 'somenteletras');
    enviar();
    expect(erroDoCampo('novaSenha')).toBe('A nova senha deve conter letras e números.');

    preencher('antiga', '12345678', '12345678');
    enviar();
    expect(erroDoCampo('novaSenha')).toBe('A nova senha deve conter letras e números.');
    expect(usuarioService.alterarSenha).not.toHaveBeenCalled();
  });

  it('recusa nova senha igual à atual', () => {
    preencher('senhaValida1', 'senhaValida1', 'senhaValida1');
    enviar();

    expect(erroDoCampo('novaSenha')).toBe('A nova senha deve ser diferente da atual.');
    expect(usuarioService.alterarSenha).not.toHaveBeenCalled();
  });

  it('recusa confirmação diferente da nova senha', () => {
    preencher('antiga', 'novaSenha1', 'novaSenha2');
    enviar();

    expect(erroDoCampo('confirmacao')).toBe('A confirmação não confere com a nova senha.');
    expect(usuarioService.alterarSenha).not.toHaveBeenCalled();
  });

  it('aceita senha atual fora do padrão novo', () => {
    preencher('123', 'novaSenha1', 'novaSenha1');
    enviar();

    expect(usuarioService.alterarSenha).toHaveBeenCalledWith({ senhaAtual: '123', novaSenha: 'novaSenha1' });
  });

  it('no sucesso envia só senha atual e nova, mostra o toast e limpa o formulário', fakeAsync(() => {
    preencher('antiga', 'novaSenha1', 'novaSenha1');
    enviar();
    tick();
    fixture.detectChanges();
    tick();

    expect(usuarioService.alterarSenha).toHaveBeenCalledWith({ senhaAtual: 'antiga', novaSenha: 'novaSenha1' });
    expect(notification.sucesso).toHaveBeenCalledWith('Senha alterada com sucesso');
    expect(campo('senhaAtual').value).toBe('');
    expect(campo('novaSenha').value).toBe('');
    expect(campo('confirmacao').value).toBe('');
    expect(erroServidor()).toBeNull();
  }));

  it('desabilita o botão enquanto envia', () => {
    const resposta = new Subject<TokenResponse>();
    usuarioService.alterarSenha.and.returnValue(resposta);
    preencher('antiga', 'novaSenha1', 'novaSenha1');
    enviar();

    const botao: HTMLButtonElement = fixture.debugElement.query(By.css('button[type="submit"]')).nativeElement;
    expect(botao.disabled).toBeTrue();
    expect(botao.textContent).toContain('Salvando...');
  });

  it('mostra no formulário a mensagem de senha atual incorreta (422)', () => {
    usuarioService.alterarSenha.and.returnValue(throwError(() => http(422, { detail: 'Senha atual incorreta.' })));
    preencher('errada', 'novaSenha1', 'novaSenha1');
    enviar();

    expect(erroServidor()).toBe('Senha atual incorreta.');
    expect(notification.sucesso).not.toHaveBeenCalled();
    expect(campo('senhaAtual').value).toBe('errada');
  });

  it('mostra os erros de campo devolvidos pelo back-end (400)', () => {
    usuarioService.alterarSenha.and.returnValue(
      throwError(() =>
        http(400, { detail: 'Um ou mais campos são inválidos.', errors: { novaSenha: 'Nova senha deve conter letras e números' } }),
      ),
    );
    preencher('antiga', 'novaSenha1', 'novaSenha1');
    enviar();

    expect(erroServidor()).toBe('Nova senha deve conter letras e números');
  });

  it('mostra mensagem genérica em erro inesperado, sem detalhes internos', () => {
    usuarioService.alterarSenha.and.returnValue(throwError(() => http(500, { detail: 'Erro interno inesperado.' })));
    preencher('antiga', 'novaSenha1', 'novaSenha1');
    enviar();

    expect(erroServidor()).toBe('Não foi possível alterar a senha. Tente novamente.');
  });

  it('não mostra erro no formulário em 401, que fica com o SessaoService', () => {
    usuarioService.alterarSenha.and.returnValue(throwError(() => http(401, { detail: 'Não autenticado.' })));
    preencher('antiga', 'novaSenha1', 'novaSenha1');
    enviar();

    expect(erroServidor()).toBeNull();
  });

  it('fora do modo obrigatório mantém os textos de Ajustes', () => {
    const texto: string = fixture.nativeElement.textContent;

    expect(texto).toContain('Gerencie os dados de acesso da sua conta.');
    expect(fixture.debugElement.query(By.css('[data-testid="aviso-troca-obrigatoria"]'))).toBeNull();
  });

  it('no modo obrigatório explica o motivo e pede a senha provisória', () => {
    fixture.componentRef.setInput('obrigatorio', true);
    fixture.detectChanges();
    const texto: string = fixture.nativeElement.textContent;

    expect(texto).toContain('Troque sua senha provisória');
    expect(texto).toContain('Senha atual (provisória)');
    expect(texto).not.toContain('Gerencie os dados de acesso da sua conta.');
  });

  it('avisa quando a senha foi alterada e não avisa quando falha', () => {
    const emitidos: void[] = [];
    fixture.componentInstance.senhaAlterada.subscribe((valor) => emitidos.push(valor));

    usuarioService.alterarSenha.and.returnValue(throwError(() => http(422, { detail: 'Senha atual incorreta.' })));
    preencher('antiga', 'novaSenha1', 'novaSenha1');
    enviar();
    expect(emitidos.length).toBe(0);

    usuarioService.alterarSenha.and.returnValue(of(RESPOSTA_TROCA));
    preencher('antiga', 'novaSenha1', 'novaSenha1');
    enviar();
    expect(emitidos.length).toBe(1);
  });
});
