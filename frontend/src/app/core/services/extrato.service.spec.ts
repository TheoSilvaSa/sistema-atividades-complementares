import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { API_BASE_URL } from '../config/api.config';
import { SILENCIAR_TOAST_ERRO } from '../interceptors/error.interceptor';
import { DownloadArquivoService } from './download-arquivo.service';
import { ExtratoService, NOME_PADRAO_EXTRATO, NOME_PADRAO_EXTRATO_CSV } from './extrato.service';
import { NotificationService } from './notification.service';

describe('ExtratoService', () => {
  let service: ExtratoService;
  let httpTesting: HttpTestingController;
  let downloadArquivo: jasmine.SpyObj<DownloadArquivoService>;
  let notification: jasmine.SpyObj<NotificationService>;

  beforeEach(() => {
    downloadArquivo = jasmine.createSpyObj<DownloadArquivoService>('DownloadArquivoService', ['salvar']);
    notification = jasmine.createSpyObj<NotificationService>('NotificationService', ['erro']);

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: DownloadArquivoService, useValue: downloadArquivo },
        { provide: NotificationService, useValue: notification },
      ],
    });
    service = TestBed.inject(ExtratoService);
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpTesting.verify());

  it('baixa o próprio extrato como blob, em requisição silenciosa, com o nome do Content-Disposition', () => {
    const pdf = new Blob(['%PDF-'], { type: 'application/pdf' });
    let concluido = false;
    service.baixarMeuExtrato().subscribe({ complete: () => (concluido = true) });

    const req = httpTesting.expectOne(`${API_BASE_URL}/aluno/extrato`);
    expect(req.request.method).toBe('GET');
    expect(req.request.responseType).toBe('blob');
    expect(req.request.context.get(SILENCIAR_TOAST_ERRO)).toBeTrue();
    req.flush(pdf, { headers: { 'Content-Disposition': 'attachment; filename="extrato-2024001-20261006.pdf"' } });

    expect(downloadArquivo.salvar).toHaveBeenCalledOnceWith(pdf, 'extrato-2024001-20261006.pdf');
    expect(concluido).toBeTrue();
  });

  it('baixa o extrato de um aluno pela rota da coordenação e usa o nome padrão sem Content-Disposition', () => {
    service.baixarExtratoDoAluno(42).subscribe();

    httpTesting.expectOne(`${API_BASE_URL}/coordenacao/alunos/42/extrato`).flush(new Blob(['%PDF-']));

    expect(downloadArquivo.salvar).toHaveBeenCalledOnceWith(jasmine.any(Blob), NOME_PADRAO_EXTRATO);
  });

  it('baixa o próprio extrato em CSV, em requisição silenciosa, com o nome do Content-Disposition', () => {
    const csv = new Blob(['﻿Matrícula;Nome'], { type: 'text/csv' });
    service.baixarMeuExtratoCsv().subscribe();

    const req = httpTesting.expectOne(`${API_BASE_URL}/aluno/extrato/csv`);
    expect(req.request.responseType).toBe('blob');
    expect(req.request.context.get(SILENCIAR_TOAST_ERRO)).toBeTrue();
    req.flush(csv, { headers: { 'Content-Disposition': 'attachment; filename="extrato-2024001-20261014.csv"' } });

    expect(downloadArquivo.salvar).toHaveBeenCalledOnceWith(csv, 'extrato-2024001-20261014.csv');
  });

  it('baixa o extrato CSV de um aluno pela rota da coordenação e usa o nome padrão sem Content-Disposition', () => {
    service.baixarExtratoDoAlunoCsv(42).subscribe();

    const req = httpTesting.expectOne(`${API_BASE_URL}/coordenacao/alunos/42/extrato/csv`);
    expect(req.request.context.get(SILENCIAR_TOAST_ERRO)).toBeTrue();
    req.flush(new Blob(['csv']));

    expect(downloadArquivo.salvar).toHaveBeenCalledOnceWith(jasmine.any(Blob), NOME_PADRAO_EXTRATO_CSV);
  });

  it('exibe toast próprio quando a geração do CSV falha', () => {
    service.baixarExtratoDoAlunoCsv(42).subscribe({ error: () => undefined });

    httpTesting
      .expectOne(`${API_BASE_URL}/coordenacao/alunos/42/extrato/csv`)
      .flush(new Blob(['{}']), { status: 500, statusText: 'Server Error' });

    expect(notification.erro).toHaveBeenCalledOnceWith('Não foi possível gerar o extrato. Tente novamente.');
    expect(downloadArquivo.salvar).not.toHaveBeenCalled();
  });

  it('não exibe toast em 401 no download do CSV', () => {
    service.baixarMeuExtratoCsv().subscribe({ error: () => undefined });

    httpTesting
      .expectOne(`${API_BASE_URL}/aluno/extrato/csv`)
      .flush(new Blob(['{}']), { status: 401, statusText: 'Unauthorized' });

    expect(notification.erro).not.toHaveBeenCalled();
  });

  it('exibe toast próprio e repassa o erro quando a geração falha', () => {
    let status: number | undefined;
    service.baixarExtratoDoAluno(42).subscribe({ error: (erro) => (status = erro.status) });

    httpTesting
      .expectOne(`${API_BASE_URL}/coordenacao/alunos/42/extrato`)
      .flush(new Blob(['{}']), { status: 404, statusText: 'Not Found' });

    expect(status).toBe(404);
    expect(notification.erro).toHaveBeenCalledOnceWith('Não foi possível gerar o extrato. Tente novamente.');
    expect(downloadArquivo.salvar).not.toHaveBeenCalled();
  });

  it('não exibe toast em 401, que já é tratado pelo interceptor de erros', () => {
    service.baixarMeuExtrato().subscribe({ error: () => undefined });

    httpTesting.expectOne(`${API_BASE_URL}/aluno/extrato`).flush(new Blob(['{}']), { status: 401, statusText: 'Unauthorized' });

    expect(notification.erro).not.toHaveBeenCalled();
  });
});
