import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';

import { CertificadoService } from '../../../core/services/certificado.service';
import { ProtocoloResponse } from '../../../core/models/dto';
import { motivoRevisaoLabel, statusBadgeClass, statusLabel } from '../../../shared/utils/status.util';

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
              <span class="rounded-full px-3 py-1 text-xs font-semibold" [class]="statusBadgeClass(protocolo.status)">
                {{ statusLabel(protocolo.status) }}
              </span>
            </div>

            <div class="mt-3 flex flex-wrap gap-x-6 gap-y-1 text-sm text-slate-600">
              @if (protocolo.cargaHorariaDeclarada !== null) {
                <span>Carga horária declarada: <strong>{{ protocolo.cargaHorariaDeclarada }}h</strong></span>
              }
              @if (protocolo.cargaHorariaAproveitada !== null) {
                <span>Horas aproveitadas: <strong>{{ protocolo.cargaHorariaAproveitada }}h</strong></span>
              }
            </div>

            @if (protocolo.motivoRevisao) {
              <p class="mt-3 rounded-lg bg-orange-50 px-3 py-2 text-xs text-orange-700">
                Motivo da revisão: {{ motivoRevisaoLabel(protocolo.motivoRevisao) }}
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
  `,
})
export class HistoricoComponent implements OnInit {
  protected readonly protocolos = signal<ProtocoloResponse[]>([]);
  protected readonly carregando = signal(true);

  protected readonly statusLabel = statusLabel;
  protected readonly statusBadgeClass = statusBadgeClass;
  protected readonly motivoRevisaoLabel = motivoRevisaoLabel;

  private readonly certificadoService = inject(CertificadoService);

  ngOnInit(): void {
    this.certificadoService.listarHistorico().subscribe({
      next: (protocolos) => {
        this.protocolos.set(protocolos);
        this.carregando.set(false);
      },
      error: () => this.carregando.set(false),
    });
  }
}
