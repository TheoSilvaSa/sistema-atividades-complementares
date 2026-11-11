import { Component, ElementRef, HostListener, Input, ViewChild, forwardRef } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { NG_VALUE_ACCESSOR, ControlValueAccessor } from '@angular/forms';

import { CategoriaResponse } from '../../../core/models/dto';
import { ModoCalculoCategoria } from '../../../core/models/enums';
import { normalizarTexto } from '../../utils/texto.util';

let proximoId = 0;

@Component({
  selector: 'app-categoria-select',
  standalone: true,
  imports: [FormsModule],
  providers: [
    {
      provide: NG_VALUE_ACCESSOR,
      useExisting: forwardRef(() => CategoriaSelectComponent),
      multi: true,
    },
  ],
  template: `
    <div class="relative">
      <button
        #trigger
        type="button"
        [id]="id"
        class="flex w-full items-center justify-between rounded-lg border border-slate-300 bg-white px-3 py-2 text-left text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500 disabled:cursor-not-allowed disabled:bg-slate-50 disabled:text-slate-400"
        [attr.aria-haspopup]="'listbox'"
        [attr.aria-expanded]="aberto"
        [disabled]="disabled"
        (click)="alternar()"
      >
        <span [class.text-slate-400]="!categoriaSelecionadaObjeto()">
          {{ categoriaSelecionadaObjeto()?.nome ?? placeholder }}
        </span>
        <span class="text-slate-400">▾</span>
      </button>

      @if (aberto) {
        <div class="fixed inset-0 z-10" (click)="fechar()"></div>

        <div class="absolute left-0 right-0 top-full z-20 mt-1 overflow-hidden rounded-lg border border-slate-200 bg-white shadow-lg">
          <input
            #buscaInput
            type="text"
            role="combobox"
            [attr.aria-expanded]="true"
            [attr.aria-controls]="listboxId"
            [attr.aria-activedescendant]="opcaoAtivaId()"
            class="w-full border-b border-slate-200 px-3 py-2 text-sm focus:outline-none"
            placeholder="Buscar categoria..."
            [(ngModel)]="termoBusca"
            (ngModelChange)="aoDigitarBusca()"
            (keydown)="aoTeclar($event)"
          />
          <ul [id]="listboxId" role="listbox" class="max-h-60 overflow-y-auto py-1 text-sm">
            @if (opcoesFiltradas().length === 0) {
              <li class="px-3 py-2 text-slate-400">Nenhuma categoria encontrada</li>
            } @else {
              @for (categoria of opcoesFiltradas(); track categoria.id; let i = $index) {
                <li
                  [id]="opcaoId(categoria.id)"
                  role="option"
                  [attr.aria-selected]="categoria.id === valor"
                  class="cursor-pointer px-3 py-2"
                  [class.bg-blue-50]="i === indiceDestacado"
                  [class.font-medium]="categoria.id === valor"
                  (mouseenter)="indiceDestacado = i"
                  (click)="selecionar(categoria)"
                >
                  <p class="text-slate-800">{{ categoria.nome }}</p>
                  <p class="text-xs text-slate-500">{{ detalheCategoria(categoria) }}</p>
                </li>
              }
            }
          </ul>
        </div>
      }
    </div>
  `,
})
export class CategoriaSelectComponent implements ControlValueAccessor {
  @Input() categorias: CategoriaResponse[] = [];
  @Input() placeholder = 'Selecione uma categoria';
  @Input() id = `categoria-select-${proximoId++}`;

  protected get listboxId(): string {
    return `${this.id}-listbox`;
  }

  protected aberto = false;
  protected termoBusca = '';
  protected indiceDestacado = 0;
  protected valor: number | null = null;
  protected disabled = false;

  @ViewChild('trigger') private triggerRef?: ElementRef<HTMLButtonElement>;
  @ViewChild('buscaInput') private buscaInputRef?: ElementRef<HTMLInputElement>;

  private onChange: (valor: number | null) => void = () => {};
  private onTouched: () => void = () => {};

  writeValue(valor: number | null): void {
    this.valor = valor;
  }

  registerOnChange(fn: (valor: number | null) => void): void {
    this.onChange = fn;
  }

  registerOnTouched(fn: () => void): void {
    this.onTouched = fn;
  }

  setDisabledState(isDisabled: boolean): void {
    this.disabled = isDisabled;
  }

  focar(): void {
    this.triggerRef?.nativeElement.focus();
  }

  @HostListener('document:keydown.escape')
  protected aoPressionarEscape(): void {
    if (this.aberto) {
      this.fechar();
    }
  }

  protected opcoesFiltradas(): CategoriaResponse[] {
    const termo = normalizarTexto(this.termoBusca.trim());
    if (!termo) {
      return this.categorias;
    }
    return this.categorias.filter((categoria) => normalizarTexto(categoria.nome).includes(termo));
  }

  protected categoriaSelecionadaObjeto(): CategoriaResponse | undefined {
    return this.categorias.find((categoria) => categoria.id === this.valor);
  }

  protected detalheCategoria(categoria: CategoriaResponse): string {
    const teto = categoria.tetoHoras === null ? 'sem limite' : `teto ${categoria.tetoHoras}h`;
    return categoria.modoCalculo === ModoCalculoCategoria.HORAS_FIXAS
      ? `${categoria.horasFixasPorComprovante}h fixas · ${teto}`
      : `${categoria.percentualAproveitamento}% de aproveitamento · ${teto}`;
  }

  protected opcaoId(categoriaId: number): string {
    return `${this.listboxId}-opt-${categoriaId}`;
  }

  protected opcaoAtivaId(): string | null {
    const ativa = this.opcoesFiltradas()[this.indiceDestacado];
    return ativa ? this.opcaoId(ativa.id) : null;
  }

  protected alternar(): void {
    if (this.aberto) {
      this.fechar();
    } else {
      this.abrir();
    }
  }

  protected abrir(): void {
    if (this.disabled) {
      return;
    }
    this.aberto = true;
    this.termoBusca = '';
    const indiceAtual = this.opcoesFiltradas().findIndex((categoria) => categoria.id === this.valor);
    this.indiceDestacado = Math.max(indiceAtual, 0);
    setTimeout(() => this.buscaInputRef?.nativeElement.focus());
  }

  protected fechar(): void {
    if (!this.aberto) {
      return;
    }
    this.aberto = false;
    this.onTouched();
    this.triggerRef?.nativeElement.focus();
  }

  protected aoDigitarBusca(): void {
    this.indiceDestacado = 0;
  }

  protected selecionar(categoria: CategoriaResponse): void {
    this.valor = categoria.id;
    this.onChange(this.valor);
    this.fechar();
  }

  protected aoTeclar(evento: KeyboardEvent): void {
    const opcoes = this.opcoesFiltradas();
    if (evento.key === 'ArrowDown') {
      evento.preventDefault();
      this.indiceDestacado = Math.min(this.indiceDestacado + 1, opcoes.length - 1);
    } else if (evento.key === 'ArrowUp') {
      evento.preventDefault();
      this.indiceDestacado = Math.max(this.indiceDestacado - 1, 0);
    } else if (evento.key === 'Enter') {
      evento.preventDefault();
      const selecionada = opcoes[this.indiceDestacado];
      if (selecionada) {
        this.selecionar(selecionada);
      }
    }
  }
}
