import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { DomSanitizer } from '@angular/platform-browser';
import { ActivatedRoute, Params, Router } from '@angular/router';
import { Subscription } from 'rxjs';

import { CategoriaService } from '../../../core/services/categoria.service';
import { ExtratoService, FormatoExtrato } from '../../../core/services/extrato.service';
import { CODIGOS_PROTOCOLO_JA_DECIDIDO, TriagemService } from '../../../core/services/triagem.service';
import { NotificationService } from '../../../core/services/notification.service';
import { CategoriaResponse, SplitScreenResponse, SugestaoAproveitamentoResponse } from '../../../core/models/dto';
import { ProblemDetail } from '../../../core/models/problem-detail';
import {
  AcaoAuditoria,
  ModoCalculoCategoria,
  MotivoRevisao,
  StatusPreliminarSugestao,
  StatusProtocolo,
} from '../../../core/models/enums';
import { motivoRevisaoLabel, statusBadgeClass, statusLabel, statusPreliminarLabel } from '../../../shared/utils/status.util';
import { urlVisualizacaoDocumento } from '../../../shared/utils/documento-url.util';
import { ApenasInteirosDirective } from '../../../shared/directives/apenas-inteiros.directive';
import { CategoriaSelectComponent } from '../../../shared/components/categoria-select/categoria-select.component';
import { VisualizadorDocumentoComponent } from '../../../shared/components/visualizador-documento/visualizador-documento.component';
import { parametrosDaFila } from '../triagem/estado-triagem';

const ERRO_URL_EXPANDIDA = 'Não foi possível carregar o documento. Feche a janela e tente novamente.';

@Component({
  selector: 'app-split-screen',
  standalone: true,
  imports: [FormsModule, DatePipe, DecimalPipe, ApenasInteirosDirective, CategoriaSelectComponent, VisualizadorDocumentoComponent],
  template: `
    @if (dados(); as d) {
      <div class="mb-4 flex items-center justify-between">
        <div>
          <h1 class="text-xl font-semibold text-slate-800">Auditoria — {{ d.alunoNome }}</h1>
          <span class="rounded-full px-3 py-1 text-xs font-semibold" [class]="statusBadgeClass(d.status)">
            {{ statusLabel(d.status) }}
          </span>
          @if (d.motivoRevisao) {
            <span class="ml-2 text-xs text-orange-600">{{ motivoRevisaoLabel(d.motivoRevisao) }}</span>
          }
        </div>
        <div class="flex items-center gap-4">
          <div class="flex gap-2">
            <button
              type="button"
              data-testid="extrato-aluno"
              class="rounded-lg border border-blue-600 px-3 py-1.5 text-sm font-medium text-blue-600 transition-colors hover:bg-blue-50 disabled:cursor-wait disabled:opacity-60"
              [disabled]="baixandoExtrato() !== null"
              (click)="baixarExtratoDoAluno(d.alunoId, 'pdf')"
            >
              {{ baixandoExtrato() === 'pdf' ? 'Gerando…' : 'Extrato PDF' }}
            </button>
            <button
              type="button"
              data-testid="extrato-aluno-csv"
              class="rounded-lg border border-blue-600 px-3 py-1.5 text-sm font-medium text-blue-600 transition-colors hover:bg-blue-50 disabled:cursor-wait disabled:opacity-60"
              [disabled]="baixandoExtrato() !== null"
              (click)="baixarExtratoDoAluno(d.alunoId, 'csv')"
            >
              {{ baixandoExtrato() === 'csv' ? 'Gerando…' : 'Extrato CSV' }}
            </button>
          </div>
          <button type="button" class="text-sm text-blue-600 hover:underline" (click)="voltar()">← Voltar para a fila</button>
        </div>
      </div>

      <div class="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <div class="overflow-hidden rounded-2xl bg-white shadow-sm">
          <div class="flex items-center justify-between border-b border-slate-100 px-4 py-3">
            <span class="text-sm font-medium text-slate-700">Documento original</span>
            <button
              type="button"
              data-testid="expandir-documento"
              class="rounded-lg border border-blue-600 px-3 py-1 text-xs font-medium text-blue-600 transition-colors hover:bg-blue-50"
              (click)="expandirDocumento()"
            >
              Expandir
            </button>
          </div>
          <iframe [src]="documentoUrlSeguro()" class="h-[70vh] w-full" title="Documento do certificado"></iframe>
        </div>

        <div class="flex flex-col gap-4">
          <div class="rounded-2xl bg-white p-5 shadow-sm">
            <div class="mb-3 flex items-center justify-between">
              <h2 class="text-sm font-semibold text-slate-700">Inferências do OCR</h2>
              <span
                class="rounded-full px-3 py-1 text-xs font-semibold"
                [class]="confiancaBadgeClass(d.confiancaOcr)"
              >
                Confiança geral: {{ d.confiancaOcr ?? 0 }}%
              </span>
            </div>
            <dl class="grid grid-cols-[1fr_auto] items-center gap-y-3 text-sm">
              <dt class="text-slate-500">Nome detectado</dt>
              <dd class="flex items-center justify-end gap-2 text-slate-800">
                <span
                  data-testid="nome-detectado"
                  [class.rounded]="nomeDivergente()"
                  [class.bg-amber-100]="nomeDivergente()"
                  [class.px-2]="nomeDivergente()"
                  [class.font-semibold]="nomeDivergente()"
                  [class.text-amber-800]="nomeDivergente()"
                  [attr.title]="nomeDivergente() ? 'Não confere com o nome do cadastro' : null"
                >{{ d.nomeAlunoDetectado ?? '—' }}</span>
                <span class="rounded-full px-2 py-0.5 text-xs font-semibold" [class]="confiancaBadgeClass(d.confiancaNome)">
                  {{ d.confiancaNome ?? 0 }}%
                </span>
              </dd>
              <dt class="text-slate-500">Nome no cadastro</dt>
              <dd class="text-right text-slate-800" data-testid="nome-cadastro">{{ d.alunoNome }}</dd>
              <dt class="text-slate-500">Carga horária</dt>
              <dd class="flex items-center justify-end gap-2 text-slate-800">
                <span>{{ d.cargaHorariaDetectada ? (d.cargaHorariaDetectada + 'h') : '—' }}</span>
                <span class="rounded-full px-2 py-0.5 text-xs font-semibold" [class]="confiancaBadgeClass(d.confiancaCargaHoraria)">
                  {{ d.confiancaCargaHoraria ?? 0 }}%
                </span>
              </dd>
              <dt class="text-slate-500">Data do evento</dt>
              <dd class="flex items-center justify-end gap-2 text-slate-800">
                <span>{{ d.dataEvento ? (d.dataEvento | date: 'dd/MM/yyyy') : '—' }}</span>
                <span class="rounded-full px-2 py-0.5 text-xs font-semibold" [class]="confiancaBadgeClass(d.confiancaDataEvento)">
                  {{ d.confiancaDataEvento ?? 0 }}%
                </span>
              </dd>
            </dl>
          </div>

          @if (!somenteLeitura()) {
            <div class="rounded-2xl bg-white p-5 shadow-sm">
              <h2 class="mb-3 text-sm font-semibold text-slate-700">Recálculo de aproveitamento</h2>

              <label class="mb-1 block text-xs font-medium text-slate-600" for="categoria">Categoria</label>
              <div class="mb-3">
                <app-categoria-select
                  id="categoria"
                  [categorias]="categorias()"
                  [(ngModel)]="categoriaSelecionada"
                  (ngModelChange)="aoAlterarCategoria()"
                />
              </div>

              <label class="mb-1 block text-xs font-medium text-slate-600" for="carga">Carga horária declarada (h)</label>
              <input
                id="carga"
                type="number"
                min="1"
                appApenasInteiros
                class="mb-3 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500"
                [(ngModel)]="cargaHorariaEditavel"
                (ngModelChange)="aoAlterarInputsDeSimulacao()"
              />

              <button
                type="button"
                class="w-full rounded-lg border border-blue-600 px-4 py-2 text-sm font-medium text-blue-600 transition-colors hover:bg-blue-50 disabled:cursor-not-allowed disabled:opacity-50"
                [disabled]="simulando() || !categoriaSelecionada || !cargaHorariaEditavel"
                (click)="simular()"
              >
                {{ simulando() ? 'Simulando...' : 'Simular recálculo' }}
              </button>

              @if (sugestao(); as s) {
                <div class="mt-3 rounded-lg bg-slate-50 p-3 text-sm">
                  <p class="font-medium" [class]="corStatusPreliminar(s.statusPreliminar)">
                    {{ statusPreliminarLabel(s.statusPreliminar) }}
                  </p>
                  <p class="mt-1 text-slate-600">Horas sugeridas: <strong>{{ s.horasAproveitaveisSugeridas | number: '1.0-0' }}h</strong></p>
                  <p class="text-slate-600" data-testid="saldo-categoria">
                    Saldo restante na categoria:
                    @if (s.saldoRestanteCategoria === null) {
                      Sem limite
                    } @else {
                      {{ s.saldoRestanteCategoria | number: '1.0-0' }}h
                    }
                  </p>
                  <p class="text-slate-600">Saldo restante no curso: {{ s.saldoRestanteCurso | number: '1.0-0' }}h</p>
                </div>
              }
            </div>

            <div class="rounded-2xl bg-white p-5 shadow-sm">
              <h2 class="mb-3 text-sm font-semibold text-slate-700">Decisão</h2>
              <label class="mb-1 block text-xs font-medium text-slate-600" for="justificativa">
                Justificativa {{ '(obrigatória para rejeição)' }}
              </label>
              <textarea
                id="justificativa"
                rows="3"
                class="mb-3 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500"
                [(ngModel)]="justificativa"
                placeholder="Explique o motivo da decisão, se necessário"
              ></textarea>

              @if (avisoDecisao(); as aviso) {
                <div role="alert" data-testid="aviso-decisao" class="mb-3 rounded-lg border border-amber-300 bg-amber-50 p-3 text-sm text-amber-800">
                  <p>{{ aviso }}</p>
                  <button
                    type="button"
                    data-testid="recarregar-protocolo"
                    class="mt-2 rounded-lg border border-amber-600 px-3 py-1 text-xs font-medium text-amber-800 transition-colors hover:bg-amber-100 disabled:cursor-wait disabled:opacity-60"
                    [disabled]="carregando()"
                    (click)="recarregar()"
                  >
                    {{ carregando() ? 'Recarregando...' : 'Recarregar' }}
                  </button>
                </div>
              }

              <div class="flex gap-2">
                <button
                  type="button"
                  class="flex-1 rounded-lg bg-emerald-600 px-4 py-2 text-sm font-medium text-white hover:bg-emerald-700 disabled:cursor-not-allowed disabled:opacity-60"
                  [disabled]="processando() || avisoDecisao() !== null"
                  (click)="decidir(acao.APROVAR)"
                >
                  Aprovar
                </button>
                <button
                  type="button"
                  class="flex-1 rounded-lg bg-red-600 px-4 py-2 text-sm font-medium text-white hover:bg-red-700 disabled:cursor-not-allowed disabled:opacity-60"
                  [disabled]="processando() || avisoDecisao() !== null"
                  (click)="decidir(acao.REJEITAR)"
                >
                  Rejeitar
                </button>
                <button
                  type="button"
                  class="flex-1 rounded-lg bg-slate-200 px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-300 disabled:cursor-not-allowed disabled:opacity-60"
                  [disabled]="processando() || avisoDecisao() !== null"
                  (click)="decidir(acao.CANCELAR)"
                >
                  Cancelar
                </button>
              </div>
            </div>
          } @else {
            <div class="rounded-2xl bg-white p-5 shadow-sm">
              <h2 class="mb-3 text-sm font-semibold text-slate-700">Protocolo finalizado</h2>
              <dl class="grid grid-cols-[1fr_auto] items-center gap-y-3 text-sm">
                <dt class="text-slate-500">Status final</dt>
                <dd class="text-right">
                  <span class="rounded-full px-3 py-1 text-xs font-semibold" [class]="statusBadgeClass(d.status)">
                    {{ statusLabel(d.status) }}
                  </span>
                </dd>
                <dt class="text-slate-500">Data da decisão</dt>
                <dd class="text-right text-slate-800">{{ d.dataAtualizacao | date: 'dd/MM/yyyy HH:mm' }}</dd>
                <dt class="text-slate-500">Coordenador avaliador</dt>
                <dd class="text-right text-slate-800">{{ d.avaliadoPorNome ?? '—' }}</dd>
                <dt class="text-slate-500">Horas aproveitadas</dt>
                <dd class="text-right text-slate-800">
                  {{ d.cargaHorariaAproveitada !== null ? (d.cargaHorariaAproveitada | number: '1.0-0') + 'h' : '—' }}
                </dd>
              </dl>
              @if (d.justificativaDecisao) {
                <div class="mt-3 rounded-lg bg-slate-50 p-3 text-sm text-slate-600">
                  <p class="mb-1 text-xs font-semibold uppercase text-slate-400">Justificativa</p>
                  {{ d.justificativaDecisao }}
                </div>
              }
            </div>
          }
        </div>
      </div>

      <app-visualizador-documento
        titulo="Documento original"
        [aberto]="documentoExpandido()"
        [url]="urlExpandidaSegura()"
        [carregando]="carregandoUrlExpandida()"
        [erro]="erroUrlExpandida()"
        (fechar)="fecharDocumentoExpandido()"
      />
    } @else if (carregando()) {
      <p class="text-sm text-slate-500">Carregando...</p>
    }
  `,
})
export class SplitScreenComponent implements OnInit, OnDestroy {
  protected readonly dados = signal<SplitScreenResponse | null>(null);
  protected readonly categorias = signal<CategoriaResponse[]>([]);
  protected readonly carregando = signal(true);
  protected readonly simulando = signal(false);
  protected readonly processando = signal(false);
  protected readonly avisoDecisao = signal<string | null>(null);
  protected readonly sugestao = signal<SugestaoAproveitamentoResponse | null>(null);
  protected readonly baixandoExtrato = signal<FormatoExtrato | null>(null);
  protected readonly documentoExpandido = signal(false);
  protected readonly carregandoUrlExpandida = signal(false);
  protected readonly erroUrlExpandida = signal<string | null>(null);
  private readonly urlExpandida = signal<string | null>(null);

  /** Mantém a mesma referência entre as detecções de mudanças: um SafeResourceUrl novo a cada
   * ciclo faria o iframe recarregar a cada tecla e, após a expiração, com a URL vencida. A coluna
   * é estreita para a barra do visualizador de PDF do Chrome, por isso o modo compacto. */
  protected readonly documentoUrlSeguro = computed(() =>
    this.sanitizer.bypassSecurityTrustResourceUrl(urlVisualizacaoDocumento(this.dados()?.presignedUrl ?? '', 'compacto')),
  );

  protected readonly urlExpandidaSegura = computed(() => {
    const url = this.urlExpandida();
    return url ? this.sanitizer.bypassSecurityTrustResourceUrl(urlVisualizacaoDocumento(url, 'completo')) : null;
  });

  protected readonly somenteLeitura = computed(() => {
    const status = this.dados()?.status;
    return status === StatusProtocolo.APROVADO || status === StatusProtocolo.REJEITADO;
  });

  protected readonly nomeDivergente = computed(
    () => this.dados()?.motivoRevisao === MotivoRevisao.DIVERGENCIA_DADOS_ALUNO,
  );

  protected categoriaSelecionada: number | null = null;
  protected cargaHorariaEditavel: number | null = null;
  protected justificativa = '';

  protected readonly acao = AcaoAuditoria;
  protected readonly statusLabel = statusLabel;
  protected readonly statusBadgeClass = statusBadgeClass;
  protected readonly motivoRevisaoLabel = motivoRevisaoLabel;
  protected readonly statusPreliminarLabel = statusPreliminarLabel;

  private protocoloId!: number;

  /** Aba, página, busca e categoria da fila de onde o protocolo foi aberto; vazio no acesso direto. */
  private parametrosDaFila: Params = {};

  /** Snapshot imutável dos valores originais do protocolo (nunca sobrescrito pela simulação). */
  private valoresOriginais: { categoriaId: number; cargaHorariaDeclarada: number | null } | null = null;

  /** Requisição de simulação em voo — cancelada a cada novo clique para evitar que uma resposta
   * atrasada de uma simulação anterior sobrescreva o resultado de uma simulação mais recente. */
  private simulacaoEmAndamento: Subscription | null = null;

  private renovacaoUrlEmAndamento: Subscription | null = null;

  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly triagemService = inject(TriagemService);
  private readonly categoriaService = inject(CategoriaService);
  private readonly notification = inject(NotificationService);
  private readonly sanitizer = inject(DomSanitizer);
  private readonly extratoService = inject(ExtratoService);

  ngOnInit(): void {
    this.protocoloId = Number(this.route.snapshot.paramMap.get('id'));
    this.parametrosDaFila = parametrosDaFila(this.route.snapshot.queryParams);
    this.categoriaService.listarAtivas().subscribe((categorias) => {
      this.categorias.set(categorias);
      this.preencherCargaHorariaTabeladaSeAplicavel(this.categoriaSelecionada);
    });

    this.carregarProtocolo();
  }

  /** Depois da recusa, mostra o protocolo como o outro coordenador o deixou. Se a busca falhar, o aviso fica para nova tentativa. */
  protected recarregar(): void {
    this.carregando.set(true);
    this.carregarProtocolo();
  }

  private carregarProtocolo(): void {
    this.triagemService.splitScreen(this.protocoloId).subscribe({
      next: (dados) => {
        this.dados.set(dados);
        this.valoresOriginais = { categoriaId: dados.categoriaId, cargaHorariaDeclarada: dados.cargaHorariaDetectada };
        this.categoriaSelecionada = dados.categoriaId;
        this.cargaHorariaEditavel = dados.cargaHorariaDetectada;
        this.preencherCargaHorariaTabeladaSeAplicavel(dados.categoriaId);
        this.avisoDecisao.set(null);
        this.sugestao.set(null);
        this.justificativa = '';
        this.carregando.set(false);
      },
      error: () => this.carregando.set(false),
    });
  }

  ngOnDestroy(): void {
    this.simulacaoEmAndamento?.unsubscribe();
    this.renovacaoUrlEmAndamento?.unsubscribe();
  }

  /** A presignedUrl da tela expira em poucos minutos e a janela recarrega o arquivo, então ela usa
   * sempre uma URL nova; o iframe da tela e o formulário não são tocados. */
  expandirDocumento(): void {
    this.renovacaoUrlEmAndamento?.unsubscribe();
    this.urlExpandida.set(null);
    this.erroUrlExpandida.set(null);
    this.carregandoUrlExpandida.set(true);
    this.documentoExpandido.set(true);

    this.renovacaoUrlEmAndamento = this.triagemService.renovarUrlDocumento(this.protocoloId).subscribe({
      next: (url) => {
        this.urlExpandida.set(url);
        this.carregandoUrlExpandida.set(false);
      },
      error: () => {
        this.erroUrlExpandida.set(ERRO_URL_EXPANDIDA);
        this.carregandoUrlExpandida.set(false);
      },
    });
  }

  fecharDocumentoExpandido(): void {
    this.renovacaoUrlEmAndamento?.unsubscribe();
    this.renovacaoUrlEmAndamento = null;
    this.documentoExpandido.set(false);
    this.carregandoUrlExpandida.set(false);
  }

  baixarExtratoDoAluno(alunoId: number, formato: FormatoExtrato): void {
    this.baixandoExtrato.set(formato);
    const concluir = () => this.baixandoExtrato.set(null);
    const download =
      formato === 'pdf'
        ? this.extratoService.baixarExtratoDoAluno(alunoId)
        : this.extratoService.baixarExtratoDoAlunoCsv(alunoId);
    download.subscribe({ complete: concluir, error: concluir });
  }

  /** Qualquer edição de categoria/carga horária invalida a prévia simulada anterior — ela nunca
   * fica visível sem corresponder exatamente aos valores atuais do formulário. */
  protected aoAlterarInputsDeSimulacao(): void {
    if (this.sugestao() !== null) {
      this.sugestao.set(null);
    }
  }

  /** Troca manual de categoria: além de invalidar a prévia, sugere a carga horária tabelada
   * quando a categoria escolhida for de horas fixas, já que o valor não varia por comprovante. */
  protected aoAlterarCategoria(): void {
    this.aoAlterarInputsDeSimulacao();
    this.preencherCargaHorariaTabeladaSeAplicavel(this.categoriaSelecionada, true);
  }

  /** Categorias de horas fixas (ex.: doação de sangue) não têm um número impresso no comprovante
   * para o OCR extrair, então o campo fica pré-preenchido com o valor tabelado da categoria para
   * facilitar a conferência — mas segue editável. Categorias percentuais não são tocadas: sem
   * carga horária detectada, o campo permanece vazio. */
  private preencherCargaHorariaTabeladaSeAplicavel(categoriaId: number | null, forcar = false): void {
    if (categoriaId === null || (!forcar && this.cargaHorariaEditavel !== null)) {
      return;
    }

    const categoria = this.categorias().find((c) => c.id === categoriaId);
    if (categoria?.modoCalculo === ModoCalculoCategoria.HORAS_FIXAS && categoria.horasFixasPorComprovante !== null) {
      this.cargaHorariaEditavel = categoria.horasFixasPorComprovante;
    }
  }

  simular(): void {
    if (!this.categoriaSelecionada || !this.cargaHorariaEditavel) {
      return;
    }

    this.simulacaoEmAndamento?.unsubscribe();

    this.simulando.set(true);
    this.simulacaoEmAndamento = this.triagemService
      .simularRecalculo(this.protocoloId, {
        categoriaId: this.categoriaSelecionada,
        cargaHorariaDeclarada: this.cargaHorariaEditavel,
      })
      .subscribe({
        next: (sugestao) => {
          this.sugestao.set(sugestao);
          this.simulando.set(false);
        },
        error: () => this.simulando.set(false),
      });
  }

  decidir(acao: AcaoAuditoria): void {
    if (acao === AcaoAuditoria.REJEITAR && !this.justificativa.trim()) {
      this.notification.erro('Informe a justificativa para rejeitar o protocolo.');
      return;
    }

    if (acao === AcaoAuditoria.CANCELAR) {
      this.processando.set(true);
      this.triagemService
        .decidir(this.protocoloId, {
          acao,
          categoriaId: null,
          cargaHorariaDeclarada: null,
          justificativa: this.justificativa.trim() || null,
        })
        .subscribe({
          next: () => {
            this.processando.set(false);
            this.notification.sucesso('Decisão registrada com sucesso.');
            this.resetarParaValoresOriginais();
            this.voltarParaFila();
          },
          error: (erro: HttpErrorResponse) => this.aoFalharDecisao(erro),
        });
      return;
    }

    if (!this.valoresOriginais) {
      return;
    }
    const categoriaMudou = this.categoriaSelecionada !== this.valoresOriginais.categoriaId;
    const cargaMudou = this.cargaHorariaEditavel !== this.valoresOriginais.cargaHorariaDeclarada;

    this.processando.set(true);
    this.triagemService
      .decidir(this.protocoloId, {
        acao,
        categoriaId: categoriaMudou ? this.categoriaSelecionada : null,
        cargaHorariaDeclarada: cargaMudou ? this.cargaHorariaEditavel : null,
        justificativa: this.justificativa.trim() || null,
      })
      .subscribe({
        next: () => {
          this.processando.set(false);
          this.notification.sucesso('Decisão registrada com sucesso.');
          this.voltarParaFila();
        },
        error: (erro: HttpErrorResponse) => this.aoFalharDecisao(erro),
      });
  }

  private aoFalharDecisao(erro: HttpErrorResponse): void {
    this.processando.set(false);
    const problema = erro.error as ProblemDetail | null;
    if (problema?.codigo && CODIGOS_PROTOCOLO_JA_DECIDIDO.includes(problema.codigo)) {
      this.avisoDecisao.set(problema.detail ?? 'Este certificado já foi decidido. Recarregue a página.');
    }
  }

  voltar(): void {
    this.resetarParaValoresOriginais();
    this.voltarParaFila();
  }

  /** Se a página da fila ficou vazia depois de uma decisão, a triagem leva à última página com protocolos. */
  private voltarParaFila(): void {
    this.router.navigate(['/coordenacao/triagem'], { queryParams: this.parametrosDaFila });
  }

  /** Descarta qualquer estado de simulação transitório: cancela requisição em voo, limpa a
   * prévia e restaura categoria/carga horária para os valores originais do protocolo. */
  private resetarParaValoresOriginais(): void {
    this.simulacaoEmAndamento?.unsubscribe();
    this.simulacaoEmAndamento = null;
    this.sugestao.set(null);
    if (this.valoresOriginais) {
      this.categoriaSelecionada = this.valoresOriginais.categoriaId;
      this.cargaHorariaEditavel = this.valoresOriginais.cargaHorariaDeclarada;
    }
  }

  protected corStatusPreliminar(status: StatusPreliminarSugestao): string {
    return status === StatusPreliminarSugestao.SUGERIDO_APROVADO ? 'text-emerald-700' : 'text-orange-700';
  }

  protected confiancaBadgeClass(valor: number | null): string {
    const confianca = valor ?? 0;
    if (confianca >= 80) {
      return 'bg-emerald-100 text-emerald-700';
    }
    if (confianca >= 50) {
      return 'bg-amber-100 text-amber-700';
    }
    return 'bg-red-100 text-red-700';
  }
}
