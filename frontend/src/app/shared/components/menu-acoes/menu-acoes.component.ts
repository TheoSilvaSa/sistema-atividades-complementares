import {
  Component,
  ElementRef,
  EventEmitter,
  HostListener,
  Input,
  OnChanges,
  Output,
  QueryList,
  ViewChild,
  ViewChildren,
  inject,
  signal,
} from '@angular/core';

export interface AcaoMenu {
  id: string;
  label: string;
}

let proximoId = 0;

const ALTURA_ITEM_PX = 36;
const MARGEM_PX = 4;

interface PosicaoMenu {
  top: number | null;
  bottom: number | null;
  right: number;
}

/**
 * Botão "⋮" com um menu de ações. O estado aberto/fechado fica com quem usa o componente, para que abrir o menu
 * de uma linha feche o de outra: o componente só pede para alternar, fechar ou executar uma ação. O menu usa
 * posição fixa, calculada a partir do botão, para não ser cortado por contêineres com overflow (como a tabela).
 */
@Component({
  selector: 'app-menu-acoes',
  standalone: true,
  template: `
    <button
      #botao
      type="button"
      data-testid="botao-menu-acoes"
      class="rounded-lg px-2 py-1 text-lg leading-none text-slate-500 transition-colors hover:bg-slate-100 hover:text-slate-700"
      aria-haspopup="menu"
      [attr.aria-controls]="menuId"
      [attr.aria-expanded]="aberto"
      [attr.aria-label]="rotulo"
      (click)="alternar.emit()"
    >
      <span aria-hidden="true">⋮</span>
    </button>
    @if (aberto) {
      <div
        [id]="menuId"
        role="menu"
        data-testid="menu-acoes"
        class="fixed z-30 w-44 overflow-hidden rounded-xl border border-slate-200 bg-white py-1 shadow-xl"
        [style.top.px]="posicao().top"
        [style.bottom.px]="posicao().bottom"
        [style.right.px]="posicao().right"
        (keydown)="navegar($event)"
      >
        @for (item of itens; track item.id) {
          <button
            #item
            type="button"
            role="menuitem"
            class="block w-full px-4 py-2 text-left text-sm text-slate-700 transition-colors hover:bg-slate-50 hover:text-blue-600 focus:bg-slate-50 focus:outline-none"
            [attr.data-testid]="'acao-' + item.id"
            (click)="escolher(item)"
          >
            {{ item.label }}
          </button>
        }
      </div>
    }
  `,
})
export class MenuAcoesComponent implements OnChanges {
  @Input({ required: true }) itens: readonly AcaoMenu[] = [];
  @Input() aberto = false;
  @Input() rotulo = 'Mais ações';

  @Output() readonly alternar = new EventEmitter<void>();
  @Output() readonly fechar = new EventEmitter<void>();
  @Output() readonly selecionar = new EventEmitter<string>();

  protected readonly menuId = `menu-acoes-${++proximoId}`;
  protected readonly posicao = signal<PosicaoMenu>({ top: 0, bottom: null, right: 0 });

  @ViewChild('botao', { static: true }) private readonly botao!: ElementRef<HTMLButtonElement>;

  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private itensMenu: HTMLButtonElement[] = [];

  /** Ao abrir, o foco vai para o primeiro item, como num menu nativo. */
  @ViewChildren('item')
  set elementosItens(lista: QueryList<ElementRef<HTMLButtonElement>>) {
    const estavaFechado = this.itensMenu.length === 0;
    this.itensMenu = lista.map((ref) => ref.nativeElement);
    if (estavaFechado) {
      this.itensMenu[0]?.focus({ preventScroll: true });
    }
  }

  ngOnChanges(): void {
    if (this.aberto) {
      this.posicionar();
    }
  }

  escolher(item: AcaoMenu): void {
    this.botao.nativeElement.focus();
    this.selecionar.emit(item.id);
  }

  navegar(evento: KeyboardEvent): void {
    const atual = this.itensMenu.indexOf(evento.target as HTMLButtonElement);
    const ultimo = this.itensMenu.length - 1;
    const destinos: Record<string, number> = {
      ArrowDown: atual >= ultimo ? 0 : atual + 1,
      ArrowUp: atual <= 0 ? ultimo : atual - 1,
      Home: 0,
      End: ultimo,
    };
    if (evento.key in destinos) {
      evento.preventDefault();
      this.itensMenu[destinos[evento.key]]?.focus();
    } else if (evento.key === 'Tab') {
      this.fechar.emit();
    }
  }

  @HostListener('document:click', ['$event'])
  fecharAoClicarFora(evento: MouseEvent): void {
    if (this.aberto && !this.host.nativeElement.contains(evento.target as Node)) {
      this.fechar.emit();
    }
  }

  @HostListener('window:scroll')
  @HostListener('window:resize')
  fecharAoRolar(): void {
    if (this.aberto) {
      this.fechar.emit();
    }
  }

  @HostListener('document:keydown.escape')
  fecharComEsc(): void {
    if (this.aberto) {
      this.fechar.emit();
      this.botao.nativeElement.focus();
    }
  }

  /** Abre abaixo do botão, alinhado à direita; sem espaço até o fim da janela, abre acima. */
  private posicionar(): void {
    const botao = this.botao.nativeElement.getBoundingClientRect();
    const alturaMenu = this.itens.length * ALTURA_ITEM_PX + 2 * MARGEM_PX;
    const right = window.innerWidth - botao.right;
    if (botao.bottom + MARGEM_PX + alturaMenu > window.innerHeight) {
      this.posicao.set({ top: null, bottom: window.innerHeight - botao.top + MARGEM_PX, right });
    } else {
      this.posicao.set({ top: botao.bottom + MARGEM_PX, bottom: null, right });
    }
  }
}
