import { Component, ElementRef, Input, ViewChild, signal } from '@angular/core';

/**
 * Exibição única da senha provisória, usada no cadastro e na redefinição de senha: campo somente leitura, botão
 * Copiar e, se a área de transferência falhar, a senha selecionada com a orientação de usar Ctrl+C. Quem usa o
 * componente cuida da janela modal e de descartar a senha ao fechar.
 */
@Component({
  selector: 'app-senha-provisoria',
  standalone: true,
  template: `
    <label class="mb-1 block text-sm font-medium text-slate-700" for="senha-provisoria">Senha provisória</label>
    <div class="flex gap-2">
      <input
        #campoSenha
        id="senha-provisoria"
        data-testid="senha-provisoria"
        type="text"
        readonly
        autocomplete="off"
        spellcheck="false"
        class="w-full rounded-lg border border-slate-300 bg-slate-50 px-3 py-2 font-mono text-base tracking-wider text-slate-800"
        [value]="senha"
        (focus)="campoSenha.select()"
      />
      <button
        #botaoCopiar
        type="button"
        data-testid="copiar-senha"
        class="whitespace-nowrap rounded-lg border border-blue-600 px-3 py-2 text-sm font-medium text-blue-600 hover:bg-blue-50"
        (click)="copiar(campoSenha)"
      >
        {{ copiada() ? 'Copiada!' : 'Copiar' }}
      </button>
    </div>
    @if (falhaAoCopiar()) {
      <p data-testid="falha-copiar" role="alert" class="mt-1 text-xs text-red-600">
        Não foi possível copiar automaticamente. A senha está selecionada: copie com Ctrl+C.
      </p>
    }

    <p data-testid="aviso-senha" class="mt-4 rounded-lg bg-amber-50 px-3 py-2 text-sm text-amber-800">
      <strong>Esta senha não será exibida novamente.</strong> Copie e repasse ao aluno antes de fechar.
      Ele terá que trocá-la no próximo acesso.
    </p>
  `,
})
export class SenhaProvisoriaComponent {
  @Input({ required: true }) senha = '';

  protected readonly copiada = signal(false);
  protected readonly falhaAoCopiar = signal(false);

  @ViewChild('botaoCopiar')
  set botaoCopiar(ref: ElementRef<HTMLButtonElement> | undefined) {
    ref?.nativeElement.focus();
  }

  async copiar(campo: HTMLInputElement): Promise<void> {
    try {
      await navigator.clipboard.writeText(this.senha);
      this.copiada.set(true);
      this.falhaAoCopiar.set(false);
    } catch {
      this.copiada.set(false);
      this.falhaAoCopiar.set(true);
      campo.focus();
      campo.select();
    }
  }
}
