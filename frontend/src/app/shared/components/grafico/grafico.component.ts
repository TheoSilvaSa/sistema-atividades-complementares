import {
  AfterViewInit,
  Component,
  ElementRef,
  Input,
  NgZone,
  OnChanges,
  OnDestroy,
  SimpleChanges,
  ViewChild,
  inject,
} from '@angular/core';
import {
  ArcElement,
  BarController,
  BarElement,
  CategoryScale,
  Chart,
  ChartConfiguration,
  ChartData,
  ChartOptions,
  DoughnutController,
  Legend,
  LinearScale,
  Tooltip,
} from 'chart.js';

Chart.register(BarController, BarElement, CategoryScale, LinearScale, DoughnutController, ArcElement, Tooltip, Legend);

export type TipoGrafico = 'bar' | 'doughnut';

@Component({
  selector: 'app-grafico',
  standalone: true,
  template: `
    <div class="relative w-full" [style.height.px]="altura">
      <canvas #canvas role="img" [attr.aria-label]="descricao"></canvas>
    </div>
    <ul class="sr-only" data-testid="grafico-valores">
      @for (rotulo of rotulos; track $index) {
        <li>{{ rotulo }}: {{ valor($index) }}</li>
      }
    </ul>
  `,
})
export class GraficoComponent implements AfterViewInit, OnChanges, OnDestroy {
  @Input({ required: true }) tipo!: TipoGrafico;
  @Input({ required: true }) dados!: ChartData<TipoGrafico>;
  @Input({ required: true }) descricao!: string;
  @Input() opcoes: ChartOptions<TipoGrafico> = {};
  @Input() altura = 260;

  @ViewChild('canvas', { static: true }) private readonly canvas!: ElementRef<HTMLCanvasElement>;

  private readonly zone = inject(NgZone);
  private grafico?: Chart<TipoGrafico>;

  protected get rotulos(): string[] {
    return (this.dados.labels ?? []).map((rotulo) => String(rotulo));
  }

  protected valor(indice: number): string {
    return String(this.dados.datasets[0]?.data[indice] ?? '');
  }

  ngAfterViewInit(): void {
    this.criar();
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (!this.grafico) {
      return;
    }
    if (changes['tipo']) {
      this.destruir();
      this.criar();
      return;
    }
    this.zone.runOutsideAngular(() => {
      this.grafico!.data = this.dados;
      this.grafico!.options = this.configuracao().options ?? {};
      this.grafico!.update();
    });
  }

  ngOnDestroy(): void {
    this.destruir();
  }

  private criar(): void {
    this.zone.runOutsideAngular(() => {
      this.grafico = new Chart(this.canvas.nativeElement, this.configuracao());
    });
  }

  private destruir(): void {
    this.grafico?.destroy();
    this.grafico = undefined;
  }

  private configuracao(): ChartConfiguration<TipoGrafico> {
    return {
      type: this.tipo,
      data: this.dados,
      options: { responsive: true, maintainAspectRatio: false, ...this.opcoes },
    };
  }
}
