import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { API_BASE_URL } from '../config/api.config';
import { SILENCIAR_TOAST_ERRO } from '../interceptors/error.interceptor';
import { SituacaoAluno } from '../models/enums';
import { AlunosCoordenacaoService } from './alunos-coordenacao.service';

describe('AlunosCoordenacaoService', () => {
  let service: AlunosCoordenacaoService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(AlunosCoordenacaoService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('lista com página, tamanho e filtros informados', () => {
    service.listar(1, 10, 'ana', SituacaoAluno.APTO).subscribe();

    const req = httpMock.expectOne((r) => r.url === `${API_BASE_URL}/coordenacao/alunos`);
    expect(req.request.method).toBe('GET');
    expect(req.request.params.toString()).toBe('page=1&size=10&termoBusca=ana&situacao=APTO');
    expect(req.request.context.get(SILENCIAR_TOAST_ERRO)).toBeFalse();
    req.flush({ content: [] });
  });

  it('cadastra com POST na rota de alunos, sem toast de erro do interceptor', () => {
    const request = { nome: 'Maria', email: 'maria@teste.com', matricula: '2026001', cursoId: 3 };

    service.cadastrar(request).subscribe();

    const req = httpMock.expectOne(`${API_BASE_URL}/coordenacao/alunos`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual(request);
    expect(req.request.context.get(SILENCIAR_TOAST_ERRO)).toBeTrue();
    req.flush({});
  });

  it('redefine a senha com POST na rota do aluno, sem corpo e sem toast de erro do interceptor', () => {
    service.redefinirSenha(7).subscribe();

    const req = httpMock.expectOne(`${API_BASE_URL}/coordenacao/alunos/7/redefinir-senha`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toBeNull();
    expect(req.request.context.get(SILENCIAR_TOAST_ERRO)).toBeTrue();
    req.flush({});
  });

  for (const acao of ['inativar', 'reativar'] as const) {
    it(`${acao} a conta com POST na rota do aluno, sem corpo e sem toast de erro do interceptor`, () => {
      service[acao](7).subscribe();

      const req = httpMock.expectOne(`${API_BASE_URL}/coordenacao/alunos/7/${acao}`);
      expect(req.request.method).toBe('POST');
      expect(req.request.body).toBeNull();
      expect(req.request.context.get(SILENCIAR_TOAST_ERRO)).toBeTrue();
      req.flush({});
    });
  }
});
