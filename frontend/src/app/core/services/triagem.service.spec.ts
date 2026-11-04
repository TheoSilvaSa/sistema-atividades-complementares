import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { API_BASE_URL } from '../config/api.config';
import { CODIGOS_TRATADOS_PELA_TELA, SILENCIAR_TOAST_ERRO } from '../interceptors/error.interceptor';
import { AcaoAuditoria } from '../models/enums';
import { TriagemService } from './triagem.service';

describe('TriagemService', () => {
  let service: TriagemService;
  let httpTesting: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(TriagemService);
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpTesting.verify());

  it('renova a URL do documento pelo split-screen, sem toast de erro', () => {
    let url: string | undefined;
    service.renovarUrlDocumento(10).subscribe((valor) => (url = valor));

    const req = httpTesting.expectOne(`${API_BASE_URL}/coordenacao/protocolos/10/split-screen`);
    expect(req.request.method).toBe('GET');
    expect(req.request.context.get(SILENCIAR_TOAST_ERRO)).toBeTrue();
    req.flush({ protocoloId: 10, presignedUrl: 'https://s3/nova' });

    expect(url).toBe('https://s3/nova');
  });

  it('envia a decisão deixando para a tela só as recusas de protocolo já decidido', () => {
    const request = { acao: AcaoAuditoria.APROVAR, categoriaId: null, cargaHorariaDeclarada: null, justificativa: null };
    service.decidir(10, request).subscribe();

    const req = httpTesting.expectOne(`${API_BASE_URL}/coordenacao/protocolos/10/decisao`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual(request);
    expect(req.request.context.get(SILENCIAR_TOAST_ERRO)).toBeFalse();
    expect(req.request.context.get(CODIGOS_TRATADOS_PELA_TELA)).toEqual(['DECISAO_CONCORRENTE', 'PROTOCOLO_JA_FINALIZADO']);
    req.flush({});
  });
});
