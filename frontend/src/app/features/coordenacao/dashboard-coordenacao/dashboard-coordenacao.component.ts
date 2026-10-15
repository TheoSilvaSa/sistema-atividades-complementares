import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { ChartData, ChartOptions } from 'chart.js';

import { DashboardService } from '../../../core/services/dashboard.service';
import { DashboardCoordenadorResponse } from '../../../core/models/dto';
import { FaixaProgresso, StatusProtocolo } from '../../../core/models/enums';
import { CartaoPainelComponent } from '../../../shared/components/cartao-painel/cartao-painel.component';
import { GraficoComponent, TipoGrafico } from '../../../shared/components/grafico/grafico.component';
import { CORES_GRAFICOS } from '../../../shared/utils/cores-graficos';
import { quebrarRotulo } from '../../../shared/utils/rotulo-grafico.util';
import { motivoRevisaoLabel, statusLabel } from '../../../shared/utils/status.util';

interface CardMetrico {
  label: string;
  valor: number;
  cor: string;
}

interface Grafico {
  dados: ChartData<TipoGrafico>;
  descricao: string;
  altura?: number;
}

const MESES_ABREVIADOS = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez'];

const FAIXAS_GRAFICO: { faixa: FaixaProgresso; rotulo: string; cor: string }[] = [
  { faixa: FaixaProgresso.DE_0_A_25, rotulo: '0–25%', cor: CORES_GRAFICOS.azul },
  { faixa: FaixaProgresso.DE_25_A_50, rotulo: '25–50%', cor: CORES_GRAFICOS.azul },
  { faixa: FaixaProgresso.DE_50_A_75, rotulo: '50–75%', cor: CORES_GRAFICOS.azul },
  { faixa: FaixaProgresso.DE_75_A_100, rotulo: '75–99%', cor: CORES_GRAFICOS.azul },
  { faixa: FaixaProgresso.CONCLUIDO, rotulo: 'Concluído', cor: CORES_GRAFICOS.esmeralda },
];

const ESCALAS = {
  grid: { color: CORES_GRAFICOS.grade },
  ticks: { color: CORES_GRAFICOS.textoEixo, precision: 0 },
  border: { display: false },
};

const OPCOES_COLUNAS: ChartOptions<TipoGrafico> = {
  plugins: { legend: { display: false } },
  scales: {
    x: { grid: { display: false }, ticks: { color: CORES_GRAFICOS.textoEixo }, border: { display: false } },
    y: { ...ESCALAS, beginAtZero: true },
  },
};

const OPCOES_BARRAS_HORIZONTAIS: ChartOptions<TipoGrafico> = {
  indexAxis: 'y',
  plugins: {
    legend: { display: false },
    tooltip: { callbacks: { title: (itens) => itens[0]?.label ?? '' } },
  },
  scales: {
    x: { ...ESCALAS, beginAtZero: true },
    y: {
      grid: { display: false },
      ticks: {
        color: CORES_GRAFICOS.textoEixo,
        callback(valor) {
          return quebrarRotulo(this.getLabelForValue(Number(valor)));
        },
      },
      border: { display: false },
    },
  },
};

@Component({
  selector: 'app-dashboard-coordenacao',
  standalone: true,
  imports: [CartaoPainelComponent, GraficoComponent],
  template: `
    <h1 class="mb-1 text-xl font-semibold text-slate-800">Dashboard da Coordenação</h1>
    <p class="mb-6 text-sm text-slate-500">Visão geral da fila de protocolos e dos discentes.</p>

    @if (dashboard(); as d) {
      <div class="grid grid-cols-2 gap-4 md:grid-cols-4">
        @for (card of cards(); track card.label) {
          <div class="rounded-2xl bg-white p-5 shadow-sm">
            <p class="text-xs font-medium uppercase tracking-wide text-slate-500">{{ card.label }}</p>
            <p class="mt-2 text-3xl font-semibold" [class]="card.cor">{{ card.valor }}</p>
          </div>
        }
      </div>

      <div class="mt-6 rounded-2xl bg-white p-6 shadow-sm">
        <h2 class="mb-4 text-sm font-semibold text-slate-700">Situação dos discentes</h2>
        <div class="flex items-center gap-6">
          <div class="flex-1">
            <div class="mb-1 flex justify-between text-xs text-slate-600">
              <span>Aptos a colar grau</span>
              <span>{{ d.totalAlunosAptos }} / {{ d.totalAlunosAptos + d.totalAlunosPendentes }}</span>
            </div>
            <div class="h-3 w-full overflow-hidden rounded-full bg-slate-100">
              <div class="h-full rounded-full bg-emerald-500" [style.width.%]="percentualAptos()"></div>
            </div>
          </div>
        </div>
      </div>
    }

    @if (carregando() || dashboard()) {
      <div class="mt-6 grid grid-cols-1 gap-6 md:grid-cols-2">
        <app-cartao-painel
          data-testid="painel-situacao"
          titulo="Situação dos certificados"
          [carregando]="carregando()"
          [vazio]="!situacaoCertificados()"
          mensagemVazio="Nenhum certificado enviado ainda."
        >
          @if (situacaoCertificados(); as grafico) {
            <app-grafico tipo="doughnut" [dados]="grafico.dados" [descricao]="grafico.descricao" [opcoes]="opcoesRosca" />
          }
        </app-cartao-painel>

        <app-cartao-painel
          data-testid="painel-faixas"
          titulo="Alunos por faixa de progresso"
          subtitulo="Percentual de horas aprovadas sobre a carga exigida do curso."
          [carregando]="carregando()"
          [vazio]="!alunosPorFaixa()"
          mensagemVazio="Nenhum aluno com carga horária definida."
        >
          @if (alunosPorFaixa(); as grafico) {
            <app-grafico tipo="bar" [dados]="grafico.dados" [descricao]="grafico.descricao" [opcoes]="opcoesColunas" />
          }
          @if (alunosSemCargaDefinida() > 0) {
            <p data-testid="alunos-sem-carga" class="mt-3 text-xs text-slate-500">
              {{ alunosSemCargaDefinida() }} {{ alunosSemCargaDefinida() === 1 ? 'aluno' : 'alunos' }} sem curso ou sem
              carga exigida definida, fora do gráfico.
            </p>
          }
        </app-cartao-painel>

        <app-cartao-painel
          data-testid="painel-categorias"
          titulo="Categorias mais usadas"
          subtitulo="As 10 categorias com mais horas aprovadas."
          [carregando]="carregando()"
          [vazio]="!categoriasMaisUsadas()"
          mensagemVazio="Nenhuma hora aprovada ainda."
        >
          @if (categoriasMaisUsadas(); as grafico) {
            <app-grafico
              tipo="bar"
              [dados]="grafico.dados"
              [descricao]="grafico.descricao"
              [opcoes]="opcoesBarrasHorizontais"
              [altura]="grafico.altura ?? 260"
            />
          }
        </app-cartao-painel>

        <app-cartao-painel
          data-testid="painel-envios"
          titulo="Envios por mês"
          subtitulo="Certificados enviados nos últimos 12 meses."
          [carregando]="carregando()"
          [vazio]="!enviosPorMes()"
          mensagemVazio="Nenhum envio nos últimos 12 meses."
        >
          @if (enviosPorMes(); as grafico) {
            <app-grafico tipo="bar" [dados]="grafico.dados" [descricao]="grafico.descricao" [opcoes]="opcoesColunas" />
          }
        </app-cartao-painel>

        <app-cartao-painel
          class="md:col-span-2"
          data-testid="painel-ia"
          titulo="Desempenho da IA"
          subtitulo="Certificados que foram direto para a auditoria, sem revisão, e motivos das revisões."
          [carregando]="carregando()"
          [vazio]="totalProcessadosIa() === 0"
          mensagemVazio="Nenhum certificado processado ainda."
        >
          @if (dashboard(); as d) {
            @if (totalProcessadosIa() > 0) {
              <div class="grid grid-cols-1 items-center gap-6 md:grid-cols-3">
                <div data-testid="percentual-direto" class="rounded-xl bg-slate-50 px-5 py-6 text-center">
                  <p class="text-4xl font-semibold text-emerald-600">{{ percentualDireto() }}%</p>
                  <p class="mt-1 text-sm text-slate-600">direto para auditoria</p>
                  <p class="mt-1 text-xs text-slate-500">
                    {{ d.totalDiretoAuditoria }} de {{ totalProcessadosIa() }} certificados sem revisão
                  </p>
                </div>
                <div class="md:col-span-2">
                  @if (revisoesPorMotivo(); as grafico) {
                    <app-grafico
                      tipo="bar"
                      [dados]="grafico.dados"
                      [descricao]="grafico.descricao"
                      [opcoes]="opcoesBarrasHorizontais"
                      [altura]="200"
                    />
                  } @else {
                    <p data-testid="sem-revisoes" class="text-sm text-slate-500">Nenhum certificado precisou de revisão.</p>
                  }
                </div>
              </div>
            }
          }
        </app-cartao-painel>
      </div>
    }
  `,
})
export class DashboardCoordenacaoComponent implements OnInit {
  protected readonly dashboard = signal<DashboardCoordenadorResponse | null>(null);
  protected readonly carregando = signal(true);

  protected readonly opcoesRosca: ChartOptions<TipoGrafico> = {
    plugins: { legend: { position: 'bottom', labels: { color: CORES_GRAFICOS.textoEixo, boxWidth: 12 } } },
  };
  protected readonly opcoesColunas = OPCOES_COLUNAS;
  protected readonly opcoesBarrasHorizontais = OPCOES_BARRAS_HORIZONTAIS;

  protected readonly cards = computed<CardMetrico[]>(() => {
    const d = this.dashboard();
    if (!d) {
      return [];
    }
    return [
      { label: statusLabel(StatusProtocolo.AGUARDANDO_AUDITORIA), valor: d.totalPendentes, cor: 'text-amber-600' },
      { label: statusLabel(StatusProtocolo.REVISAO_NECESSARIA), valor: d.totalEmAnalise, cor: 'text-orange-600' },
      { label: 'Aprovados', valor: d.totalAprovados, cor: 'text-emerald-600' },
      { label: 'Rejeitados', valor: d.totalRejeitados, cor: 'text-red-600' },
    ];
  });

  protected readonly situacaoCertificados = computed<Grafico | null>(() => {
    const d = this.dashboard();
    if (!d) {
      return null;
    }
    const fatias = [
      { status: StatusProtocolo.AGUARDANDO_AUDITORIA, valor: d.totalPendentes, cor: CORES_GRAFICOS.ambar },
      { status: StatusProtocolo.REVISAO_NECESSARIA, valor: d.totalEmAnalise, cor: CORES_GRAFICOS.laranja },
      { status: StatusProtocolo.APROVADO, valor: d.totalAprovados, cor: CORES_GRAFICOS.esmeralda },
      { status: StatusProtocolo.REJEITADO, valor: d.totalRejeitados, cor: CORES_GRAFICOS.vermelho },
    ];
    if (fatias.every((fatia) => fatia.valor === 0)) {
      return null;
    }
    return {
      descricao: 'Gráfico de rosca com a quantidade de certificados por situação.',
      dados: {
        labels: fatias.map((fatia) => statusLabel(fatia.status)),
        datasets: [
          { data: fatias.map((fatia) => fatia.valor), backgroundColor: fatias.map((fatia) => fatia.cor), borderWidth: 0 },
        ],
      },
    };
  });

  protected readonly alunosSemCargaDefinida = computed(
    () => this.dashboard()?.alunosPorFaixa.find((item) => item.faixa === FaixaProgresso.SEM_CARGA_DEFINIDA)?.quantidade ?? 0,
  );

  protected readonly alunosPorFaixa = computed<Grafico | null>(() => {
    const d = this.dashboard();
    if (!d) {
      return null;
    }
    const valores = FAIXAS_GRAFICO.map(
      ({ faixa }) => d.alunosPorFaixa.find((item) => item.faixa === faixa)?.quantidade ?? 0,
    );
    if (valores.every((valor) => valor === 0)) {
      return null;
    }
    return {
      descricao: 'Gráfico de colunas com a quantidade de alunos em cada faixa de progresso.',
      dados: {
        labels: FAIXAS_GRAFICO.map((item) => item.rotulo),
        datasets: [
          {
            label: 'Alunos',
            data: valores,
            backgroundColor: FAIXAS_GRAFICO.map((item) => item.cor),
            borderRadius: 6,
            maxBarThickness: 48,
          },
        ],
      },
    };
  });

  protected readonly categoriasMaisUsadas = computed<Grafico | null>(() => {
    const categorias = this.dashboard()?.categoriasMaisUsadas ?? [];
    if (categorias.length === 0) {
      return null;
    }
    return {
      descricao: 'Gráfico de barras horizontais com as categorias que mais somam horas aprovadas.',
      altura: Math.max(160, categorias.length * 42 + 40),
      dados: {
        labels: categorias.map((categoria) => (categoria.ativa ? categoria.nome : `${categoria.nome} (inativa)`)),
        datasets: [
          {
            label: 'Horas aprovadas',
            data: categorias.map((categoria) => categoria.horasAprovadas),
            backgroundColor: CORES_GRAFICOS.esmeralda,
            borderRadius: 6,
            maxBarThickness: 22,
          },
        ],
      },
    };
  });

  protected readonly enviosPorMes = computed<Grafico | null>(() => {
    const meses = this.dashboard()?.enviosPorMes ?? [];
    if (meses.every((mes) => mes.quantidade === 0)) {
      return null;
    }
    return {
      descricao: 'Gráfico de colunas com a quantidade de certificados enviados em cada um dos últimos 12 meses.',
      dados: {
        labels: meses.map((mes) => `${MESES_ABREVIADOS[mes.mes - 1]}/${String(mes.ano).slice(-2)}`),
        datasets: [
          {
            label: 'Envios',
            data: meses.map((mes) => mes.quantidade),
            backgroundColor: CORES_GRAFICOS.azul,
            borderRadius: 6,
            maxBarThickness: 32,
          },
        ],
      },
    };
  });

  protected readonly totalProcessadosIa = computed(() => {
    const d = this.dashboard();
    if (!d) {
      return 0;
    }
    return d.totalDiretoAuditoria + d.revisoesPorMotivo.reduce((soma, item) => soma + item.quantidade, 0);
  });

  protected readonly percentualDireto = computed(() => {
    const total = this.totalProcessadosIa();
    return total === 0 ? 0 : Math.round((this.dashboard()!.totalDiretoAuditoria / total) * 100);
  });

  protected readonly revisoesPorMotivo = computed<Grafico | null>(() => {
    const motivos = this.dashboard()?.revisoesPorMotivo ?? [];
    if (motivos.every((item) => item.quantidade === 0)) {
      return null;
    }
    return {
      descricao: 'Gráfico de barras horizontais com a quantidade de certificados por motivo de revisão.',
      dados: {
        labels: motivos.map((item) => motivoRevisaoLabel(item.motivo) ?? item.motivo),
        datasets: [
          {
            label: 'Certificados',
            data: motivos.map((item) => item.quantidade),
            backgroundColor: CORES_GRAFICOS.laranja,
            borderRadius: 6,
            maxBarThickness: 22,
          },
        ],
      },
    };
  });

  private readonly dashboardService = inject(DashboardService);

  ngOnInit(): void {
    this.dashboardService.dashboardCoordenador().subscribe({
      next: (d) => {
        this.dashboard.set(d);
        this.carregando.set(false);
      },
      error: () => this.carregando.set(false),
    });
  }

  protected percentualAptos(): number {
    const d = this.dashboard();
    if (!d) {
      return 0;
    }
    const total = d.totalAlunosAptos + d.totalAlunosPendentes;
    return total === 0 ? 0 : Math.round((d.totalAlunosAptos / total) * 100);
  }
}
