import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { API_BASE_URL } from '../config/api.config';
import { SILENCIAR_TOAST_ERRO } from '../interceptors/error.interceptor';
import { NotificacaoResponse } from '../models/dto';
import { TipoNotificacao } from '../models/enums';
import { NotificacoesAlunoService } from './notificacoes-aluno.service';

const URL = `${API_BASE_URL}/aluno/notificacoes`;

function notificacao(id: number, lida: boolean): NotificacaoResponse {
  return {
    id,
    protocoloId: id * 10,
    tipo: TipoNotificacao.APROVADO,
    titulo: 'Certificado aprovado',
    mensagem: 'Mensagem',
    lida,
    dataCriacao: '2026-10-04T12:00:00Z',
  };
}

describe('NotificacoesAlunoService', () => {
  let service: NotificacoesAlunoService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(NotificacoesAlunoService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('atualiza o contador de não lidas sem exibir toast em caso de erro', () => {
    service.atualizarContagem().subscribe();

    const req = http.expectOne(`${URL}/nao-lidas/contagem`);
    expect(req.request.method).toBe('GET');
    expect(req.request.context.get(SILENCIAR_TOAST_ERRO)).toBeTrue();
    req.flush({ naoLidas: 3 });

    expect(service.naoLidas()).toBe(3);
  });

  it('carrega as 10 notificações mais recentes', () => {
    service.carregarRecentes().subscribe();

    const req = http.expectOne((r) => r.url === URL);
    expect(req.request.params.get('limite')).toBe('10');
    req.flush([notificacao(1, false)]);

    expect(service.recentes().length).toBe(1);
  });

  it('marca uma notificação como lida e decrementa o contador', () => {
    service.atualizarContagem().subscribe();
    http.expectOne(`${URL}/nao-lidas/contagem`).flush({ naoLidas: 2 });
    service.carregarRecentes().subscribe();
    http.expectOne((r) => r.url === URL).flush([notificacao(1, false), notificacao(2, false)]);

    service.marcarComoLida(1).subscribe();
    const req = http.expectOne(`${URL}/1/lida`);
    expect(req.request.method).toBe('PATCH');
    req.flush(null, { status: 204, statusText: 'No Content' });

    expect(service.recentes().find((n) => n.id === 1)?.lida).toBeTrue();
    expect(service.naoLidas()).toBe(1);
  });

  it('marca todas como lidas e zera o contador', () => {
    service.carregarRecentes().subscribe();
    http.expectOne((r) => r.url === URL).flush([notificacao(1, false), notificacao(2, false)]);

    service.marcarTodasComoLidas().subscribe();
    const req = http.expectOne(`${URL}/lidas`);
    expect(req.request.method).toBe('PATCH');
    req.flush({ atualizadas: 2 });

    expect(service.recentes().every((n) => n.lida)).toBeTrue();
    expect(service.naoLidas()).toBe(0);
  });

  it('limpa o estado ao encerrar a sessão', () => {
    service.atualizarContagem().subscribe();
    http.expectOne(`${URL}/nao-lidas/contagem`).flush({ naoLidas: 5 });

    service.limpar();

    expect(service.naoLidas()).toBe(0);
    expect(service.recentes()).toEqual([]);
  });
});
