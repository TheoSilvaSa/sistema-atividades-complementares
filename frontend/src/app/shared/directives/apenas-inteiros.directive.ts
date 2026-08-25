import { Directive, HostListener } from '@angular/core';

const TECLAS_DE_CONTROLE = new Set([
  'Backspace',
  'Delete',
  'Tab',
  'Escape',
  'Enter',
  'ArrowLeft',
  'ArrowRight',
  'ArrowUp',
  'ArrowDown',
  'Home',
  'End',
]);

const ATALHOS_DE_SISTEMA = new Set(['a', 'c', 'v', 'x', 'z']);

/**
 * Bloqueia, em tempo real, a digitação de qualquer caractere que não seja dígito em campos
 * numéricos inteiros — necessário porque o `<input type="number">` nativo do HTML5 não protege
 * contra letras/símbolos de forma consistente entre navegadores (o Firefox/Gecko, em particular,
 * aceita livremente qualquer caractere alfabético no campo, só validando no submit).
 */
@Directive({
  selector: '[appApenasInteiros]',
  standalone: true,
})
export class ApenasInteirosDirective {
  @HostListener('keydown', ['$event'])
  protected aoPressionarTecla(evento: KeyboardEvent): void {
    if (TECLAS_DE_CONTROLE.has(evento.key)) {
      return;
    }
    if ((evento.ctrlKey || evento.metaKey) && ATALHOS_DE_SISTEMA.has(evento.key.toLowerCase())) {
      return;
    }
    if (/^\d$/.test(evento.key)) {
      return;
    }
    evento.preventDefault();
  }

  @HostListener('input', ['$event'])
  protected aoDigitar(evento: Event): void {
    this.sanitizar(evento.target as HTMLInputElement);
  }

  @HostListener('paste', ['$event'])
  protected aoColar(evento: ClipboardEvent): void {
    evento.preventDefault();
    const input = evento.target as HTMLInputElement;
    const textoColado = evento.clipboardData?.getData('text') ?? '';
    const inicio = input.selectionStart ?? input.value.length;
    const fim = input.selectionEnd ?? input.value.length;
    input.value = input.value.slice(0, inicio) + textoColado + input.value.slice(fim);
    this.sanitizar(input);
  }

  private sanitizar(input: HTMLInputElement): void {
    const valorSanitizado = input.value.replace(/\D/g, '');
    if (valorSanitizado !== input.value) {
      input.value = valorSanitizado;
      input.dispatchEvent(new Event('input'));
    }
  }
}
