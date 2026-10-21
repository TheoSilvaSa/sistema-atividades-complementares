import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { API_BASE_URL } from '../config/api.config';
import { SILENCIAR_TOAST_ERRO } from '../interceptors/error.interceptor';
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
});
