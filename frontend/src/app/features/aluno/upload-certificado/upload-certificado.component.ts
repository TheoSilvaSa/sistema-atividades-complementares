import { HttpEventType } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';

import { CertificadoService } from '../../../core/services/certificado.service';
import { NotificacoesAlunoService } from '../../../core/services/notificacoes-aluno.service';
import { NotificationService } from '../../../core/services/notification.service';
import { CategoriaResponse } from '../../../core/models/dto';
import { CategoriaSelectComponent } from '../../../shared/components/categoria-select/categoria-select.component';
import { OverlayCarregamentoComponent } from '../../../shared/components/overlay-carregamento/overlay-carregamento.component';

const TAMANHO_MAXIMO_BYTES = 5 * 1024 * 1024;
const TIPOS_PERMITIDOS = ['application/pdf', 'image/png', 'image/jpeg'];

@Component({
  selector: 'app-upload-certificado',
  standalone: true,
  imports: [FormsModule, CategoriaSelectComponent, OverlayCarregamentoComponent],
  template: `
    <div class="mx-auto max-w-xl">
      <h1 class="mb-1 text-xl font-semibold text-slate-800">Enviar Certificado</h1>
      <p class="mb-6 text-sm text-slate-500">
        Formatos aceitos: PDF, PNG ou JPEG — tamanho máximo de 5MB.
      </p>

      <div class="rounded-2xl bg-white p-6 shadow-sm">
        <label class="mb-1 block text-sm font-medium text-slate-700" for="categoria">Categoria da atividade</label>
        <div class="mb-4">
          <app-categoria-select id="categoria" [categorias]="categorias()" [(ngModel)]="categoriaId" />
        </div>

        <label class="mb-1 block text-sm font-medium text-slate-700" for="arquivo">Arquivo do certificado</label>
        <input
          id="arquivo"
          type="file"
          accept=".pdf,.png,.jpg,.jpeg,application/pdf,image/png,image/jpeg"
          class="mb-1 w-full rounded-lg border border-dashed border-slate-300 px-3 py-2 text-sm file:mr-3 file:rounded-md file:border-0 file:bg-blue-50 file:px-3 file:py-1.5 file:text-sm file:font-medium file:text-blue-700 hover:file:bg-blue-100"
          (change)="onArquivoSelecionado($event)"
        />

        @if (arquivoSelecionado()) {
          <p class="mb-4 text-xs text-slate-500">
            Selecionado: {{ arquivoSelecionado()!.name }} ({{ (arquivoSelecionado()!.size / 1024 / 1024).toFixed(2) }} MB)
          </p>
        }

        @if (erroArquivo()) {
          <p class="mb-4 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{{ erroArquivo() }}</p>
        }

        @if (progresso(); as p) {
          <div class="mb-4 h-2 w-full overflow-hidden rounded-full bg-slate-100">
            <div class="h-full bg-blue-600 transition-all" [style.width.%]="p"></div>
          </div>
        }

        <button
          type="button"
          data-testid="botao-enviar"
          class="w-full rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-blue-700 disabled:cursor-not-allowed disabled:opacity-60"
          [disabled]="enviando() || !arquivoSelecionado() || !categoriaId"
          (click)="enviar()"
        >
          {{ enviando() ? 'Enviando... ' + (progresso() ?? 0) + '%' : 'Enviar certificado' }}
        </button>
      </div>
    </div>

    <app-overlay-carregamento [aberto]="enviando()" [mensagem]="mensagemEnvio()" />
  `,
})
export class UploadCertificadoComponent implements OnInit {
  protected readonly categorias = signal<CategoriaResponse[]>([]);
  protected categoriaId: number | null = null;
  protected readonly arquivoSelecionado = signal<File | null>(null);
  protected readonly erroArquivo = signal<string | null>(null);
  protected readonly progresso = signal<number | null>(null);
  protected readonly enviando = signal(false);
  protected readonly mensagemEnvio = computed(() => {
    const progresso = this.progresso() ?? 0;
    return progresso >= 100
      ? 'Analisando o certificado com IA... isso pode levar até 1 minuto.'
      : `Enviando arquivo... ${progresso}%`;
  });

  private readonly certificadoService = inject(CertificadoService);
  private readonly notification = inject(NotificationService);
  private readonly notificacoesAluno = inject(NotificacoesAlunoService);
  private readonly router = inject(Router);

  ngOnInit(): void {
    this.certificadoService.listarCategoriasAtivas().subscribe((categorias) => this.categorias.set(categorias));
  }

  onArquivoSelecionado(event: Event): void {
    const input = event.target as HTMLInputElement;
    const arquivo = input.files?.[0] ?? null;
    this.erroArquivo.set(null);
    this.arquivoSelecionado.set(null);

    if (!arquivo) {
      return;
    }
    if (arquivo.size > TAMANHO_MAXIMO_BYTES) {
      this.erroArquivo.set('O arquivo excede o tamanho máximo permitido de 5MB.');
      input.value = '';
      return;
    }
    if (!TIPOS_PERMITIDOS.includes(arquivo.type)) {
      this.erroArquivo.set('Formato não suportado. Envie um arquivo PDF, PNG ou JPEG.');
      input.value = '';
      return;
    }

    this.arquivoSelecionado.set(arquivo);
  }

  enviar(): void {
    const arquivo = this.arquivoSelecionado();
    if (!arquivo || !this.categoriaId) {
      return;
    }

    this.enviando.set(true);
    this.progresso.set(0);

    this.certificadoService.enviar(arquivo, this.categoriaId).subscribe({
      next: (event) => {
        if (event.type === HttpEventType.UploadProgress && event.total) {
          this.progresso.set(Math.round((100 * event.loaded) / event.total));
        } else if (event.type === HttpEventType.Response) {
          this.enviando.set(false);
          this.notificacoesAluno.sincronizarContagem();
          this.notification.sucesso('Certificado enviado com sucesso! Acompanhe o status no histórico.');
          this.router.navigate(['/aluno/historico']);
        }
      },
      error: () => {
        this.enviando.set(false);
        this.progresso.set(null);
      },
    });
  }
}
