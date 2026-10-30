import { Component, HostListener, OnInit, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { DomSanitizer } from '@angular/platform-browser';

import { CertificadoService } from '../../../core/services/certificado.service';
import { NotificationService } from '../../../core/services/notification.service';
import { ProtocoloResponse } from '../../../core/models/dto';
import { mensagemRevisaoAluno, statusAlunoBadgeClass, statusAlunoLabel } from '../../../shared/utils/status.util';
import { urlVisualizacaoDocumento } from '../../../shared/utils/documento-url.util';

@Component({
  selector: 'app-historico',
  standalone: true,
  imports: [DatePipe],
  template: `
    <h1 class="mb-1 text-xl font-semibold text-slate-800">Histórico de Certificados</h1>
    <p class="mb-6 text-sm text-slate-500">Acompanhe o status de cada certificado enviado.</p>

    @if (carregando()) {
      <p class="text-sm text-slate-500">Carregando...</p>
    } @else if (protocolos().length === 0) {
      <div class="rounded-2xl bg-white p-8 text-center text-sm text-slate-500 shadow-sm">
        Você ainda não enviou nenhum certificado.
      </div>
    } @else {
      <div class="flex flex-col gap-3">
        @for (protocolo of protocolos(); track protocolo.id) {
          <div class="rounded-2xl bg-white p-5 shadow-sm">
            <div class="flex flex-wrap items-start justify-between gap-2">
              <div>
                <p class="font-medium text-slate-800">{{ protocolo.categoriaNome }}</p>
                <p class="text-xs text-slate-500">Enviado em {{ protocolo.dataEnvio | date: 'dd/MM/yyyy HH:mm' }}</p>
              </div>
              <div class="flex items-center gap-3">
                <button type="button" class="text-xs text-blue-600 hover:underline" (click)="abrirDocumento(protocolo)">
                  Ver comprovante
                </button>
                <span
                  class="rounded-full px-3 py-1 text-xs font-semibold"
                  [class]="statusAlunoBadgeClass(protocolo.status)"
                  data-testid="status-protocolo"
                >
                  {{ statusAlunoLabel(protocolo.status) }}
                </span>
              </div>
            </div>

            <div class="mt-3 flex flex-wrap gap-x-6 gap-y-1 text-sm text-slate-600">
              @if (protocolo.cargaHorariaDeclarada !== null) {
                <span>Carga horária declarada: <strong>{{ protocolo.cargaHorariaDeclarada }}h</strong></span>
              }
              @if (protocolo.cargaHorariaAproveitada !== null) {
                <span>Horas aproveitadas: <strong>{{ protocolo.cargaHorariaAproveitada }}h</strong></span>
              }
            </div>

            @if (mensagemRevisaoAluno(protocolo.status, protocolo.motivoRevisao); as mensagem) {
              <p class="mt-3 rounded-lg bg-orange-50 px-3 py-2 text-xs text-orange-700" data-testid="mensagem-revisao">
                {{ mensagem }}
              </p>
            }

            @if (protocolo.justificativaDecisao) {
              <p class="mt-3 rounded-lg bg-slate-50 px-3 py-2 text-xs text-slate-600">
                <strong>Parecer da coordenação:</strong> {{ protocolo.justificativaDecisao }}
              </p>
            }
          </div>
        }
      </div>
    }

    @if (modalAberto()) {
      <div class="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4" (click)="fecharModal()">
        <div
          class="flex h-[85vh] w-full max-w-3xl flex-col overflow-hidden rounded-2xl bg-white shadow-xl"
          (click)="$event.stopPropagation()"
        >
          <div class="flex items-center justify-between border-b border-slate-100 px-5 py-3">
            <div>
              <p class="text-sm font-semibold text-slate-800">{{ protocoloSelecionado()?.categoriaNome }}</p>
              <p class="text-xs text-slate-500">Enviado em {{ protocoloSelecionado()?.dataEnvio | date: 'dd/MM/yyyy HH:mm' }}</p>
            </div>
            <button
              type="button"
              class="rounded-full p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
              aria-label="Fechar"
              (click)="fecharModal()"
            >
              ✕
            </button>
          </div>

          <div class="flex-1 overflow-hidden bg-slate-50">
            @if (carregandoDocumento()) {
              <div class="flex h-full items-center justify-center text-sm text-slate-500">Carregando comprovante...</div>
            } @else if (documentoUrl()) {
              <iframe [src]="documentoUrlSeguro()" class="h-full w-full" title="Comprovante do certificado"></iframe>
            }
          </div>

          <div class="border-t border-slate-100 px-5 py-3 text-right">
            <button
              type="button"
              class="rounded-lg border border-slate-300 px-4 py-2 text-sm text-slate-600 hover:bg-slate-50"
              (click)="fecharModal()"
            >
              Fechar
            </button>
          </div>
        </div>
      </div>
    }
  `,
})
export class HistoricoComponent implements OnInit {
  protected readonly protocolos = signal<ProtocoloResponse[]>([]);
  protected readonly carregando = signal(true);

  protected readonly modalAberto = signal(false);
  protected readonly carregandoDocumento = signal(false);
  protected readonly protocoloSelecionado = signal<ProtocoloResponse | null>(null);
  protected readonly documentoUrl = signal<string | null>(null);

  /** Mantém a mesma referência entre as detecções de mudanças (como as do polling do sino): um
   * SafeResourceUrl novo a cada ciclo recarregaria o comprovante e, após a expiração, com a URL vencida. */
  protected readonly documentoUrlSeguro = computed(() =>
    this.sanitizer.bypassSecurityTrustResourceUrl(urlVisualizacaoDocumento(this.documentoUrl() ?? '', 'completo')),
  );

  protected readonly statusAlunoLabel = statusAlunoLabel;
  protected readonly statusAlunoBadgeClass = statusAlunoBadgeClass;
  protected readonly mensagemRevisaoAluno = mensagemRevisaoAluno;

  private readonly certificadoService = inject(CertificadoService);
  private readonly notification = inject(NotificationService);
  private readonly sanitizer = inject(DomSanitizer);

  ngOnInit(): void {
    this.certificadoService.listarHistorico().subscribe({
      next: (protocolos) => {
        this.protocolos.set(protocolos);
        this.carregando.set(false);
      },
      error: () => this.carregando.set(false),
    });
  }

  @HostListener('document:keydown.escape')
  protected aoPressionarEscape(): void {
    if (this.modalAberto()) {
      this.fecharModal();
    }
  }

  abrirDocumento(protocolo: ProtocoloResponse): void {
    this.protocoloSelecionado.set(protocolo);
    this.modalAberto.set(true);
    this.carregandoDocumento.set(true);
    this.documentoUrl.set(null);

    this.certificadoService.obterDocumento(protocolo.id).subscribe({
      next: (documento) => {
        this.documentoUrl.set(documento.presignedUrl);
        this.carregandoDocumento.set(false);
      },
      error: () => {
        this.notification.erro('Não foi possível carregar o comprovante.');
        this.fecharModal();
      },
    });
  }

  fecharModal(): void {
    this.modalAberto.set(false);
    this.carregandoDocumento.set(false);
    this.protocoloSelecionado.set(null);
    this.documentoUrl.set(null);
  }

}
