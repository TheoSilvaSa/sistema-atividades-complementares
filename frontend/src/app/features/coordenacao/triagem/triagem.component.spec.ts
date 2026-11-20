import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { ActivatedRoute, NavigationExtras, Params, Router } from '@angular/router';
import { BehaviorSubject, Observable, Subject, of } from 'rxjs';

import { CategoriaService } from '../../../core/services/categoria.service';
import { TriagemService } from '../../../core/services/triagem.service';
import { CategoriaResponse, TriagemItemResponse } from '../../../core/models/dto';
import { EixoAcademico, ModoCalculoCategoria, StatusProtocolo } from '../../../core/models/enums';
import { Page } from '../../../core/models/page';
import { TriagemComponent } from './triagem.component';

const CATEGORIAS: CategoriaResponse[] = [3, 5].map((id) => ({
  id,
  nome: `Categoria ${id}`,
  tetoHoras: 40,
  eixoAcademico: EixoAcademico.ENSINO,
  modoCalculo: ModoCalculoCategoria.PERCENTUAL,
  percentualAproveitamento: 100,
  horasFixasPorComprovante: null,
  horasMinimasComprovante: null,
  horasMaximasComprovante: null,
  ativa: true,
}));

function item(protocoloId: number): TriagemItemResponse {
  return {
    protocoloId,
    alunoNome: `Aluno ${protocoloId}`,
    alunoMatricula: `M${protocoloId}`,
    categoriaNome: 'Categoria 3',
    status: StatusProtocolo.AGUARDANDO_AUDITORIA,
    motivoRevisao: null,
    cargaHorariaDeclarada: 10,
    cargaHorariaAproveitada: null,
    dataEnvio: '2026-11-01T10:00:00',
    dataAtualizacao: '2026-11-01T10:00:00',
    justificativaDecisao: null,
    avaliadoPorNome: null,
  };
}

/** Simula o servidor: `total` protocolos em páginas de 10, com a página pedida vazia quando está fora do intervalo. */
function pagina(numero: number, total: number): Page<TriagemItemResponse> {
  const totalPages = Math.ceil(total / 10);
  const inicio = numero * 10;
  const quantidade = Math.max(Math.min(10, total - inicio), 0);
  const content = Array.from({ length: quantidade }, (_, i) => item(inicio + i + 1));
  return {
    content,
    totalElements: total,
    totalPages,
    number: numero,
    size: 10,
    first: numero === 0,
    last: numero >= totalPages - 1,
    numberOfElements: content.length,
  };
}

describe('TriagemComponent', () => {
  let fixture: ComponentFixture<TriagemComponent>;
  let triagemService: jasmine.SpyObj<TriagemService>;
  let categoriaService: jasmine.SpyObj<CategoriaService>;
  let router: jasmine.SpyObj<Router>;
  let parametros$: BehaviorSubject<Params>;
  let totalNoServidor: number;

  beforeEach(() => {
    totalNoServidor = 35;
    parametros$ = new BehaviorSubject<Params>({});
    triagemService = jasmine.createSpyObj<TriagemService>('TriagemService', ['listarTriagem']);
    triagemService.listarTriagem.and.callFake((_status, page) => of(pagina(page, totalNoServidor)));
    categoriaService = jasmine.createSpyObj<CategoriaService>('CategoriaService', ['listarAtivas']);
    categoriaService.listarAtivas.and.returnValue(of(CATEGORIAS));

    router = jasmine.createSpyObj<Router>('Router', ['navigate']);
    router.navigate.and.callFake((comandos: unknown[], extras?: NavigationExtras) => {
      if (comandos.length === 0) {
        parametros$.next(extras?.queryParams ?? {});
      }
      return Promise.resolve(true);
    });

    const route = {
      queryParams: parametros$,
      get snapshot() {
        return { queryParams: parametros$.value };
      },
    };

    TestBed.configureTestingModule({
      imports: [TriagemComponent],
      providers: [
        { provide: TriagemService, useValue: triagemService },
        { provide: CategoriaService, useValue: categoriaService },
        { provide: Router, useValue: router },
        { provide: ActivatedRoute, useValue: route },
      ],
    });
  });

  function criar(params: Params = {}): void {
    parametros$.next(params);
    fixture = TestBed.createComponent(TriagemComponent);
    fixture.detectChanges();
  }

  function botao(texto: string): HTMLButtonElement {
    const botoes = Array.from(fixture.nativeElement.querySelectorAll('button')) as HTMLButtonElement[];
    return botoes.find((b) => b.textContent?.trim() === texto)!;
  }

  function clicar(texto: string): void {
    botao(texto).click();
    fixture.detectChanges();
  }

  function ultimaListagem(): unknown[] {
    return triagemService.listarTriagem.calls.mostRecent().args;
  }

  function urlAtual(): Params {
    return parametros$.value;
  }

  function navegacoesDaUrl(): NavigationExtras[] {
    return router.navigate.calls
      .all()
      .filter((chamada) => (chamada.args[0] as unknown[]).length === 0)
      .map((chamada) => chamada.args[1] as NavigationExtras);
  }

  function resumoPaginacao(): string {
    return (fixture.nativeElement as HTMLElement).textContent!.match(/Página \d+ de \d+/)![0];
  }

  it('sem parâmetros, lista a primeira página do fluxo regular sem filtros e sem mexer na URL', () => {
    criar();

    expect(triagemService.listarTriagem).toHaveBeenCalledOnceWith([StatusProtocolo.AGUARDANDO_AUDITORIA], 0, 10, undefined, '');
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('restaura aba, página, busca e categoria a partir da URL', fakeAsync(() => {
    criar({ aba: 'excecoes', pagina: '2', busca: 'joao', categoria: '5' });
    tick();

    expect(ultimaListagem()).toEqual([[StatusProtocolo.REVISAO_NECESSARIA], 1, 10, 5, 'joao']);
    expect(fixture.nativeElement.querySelector('input').value).toBe('joao');
    expect(resumoPaginacao()).toBe('Página 2 de 4');
  }));

  it('usa os status do histórico na aba Histórico', () => {
    criar({ aba: 'historico' });

    expect(ultimaListagem()[0]).toEqual([StatusProtocolo.APROVADO, StatusProtocolo.REJEITADO]);
  });

  it('corrige a URL com valores inválidos e desconhecidos antes de listar', () => {
    criar({ aba: 'outra', pagina: 'abc', categoria: 'x', busca: '  ', extra: '1' });

    expect(navegacoesDaUrl()).toEqual([jasmine.objectContaining({ queryParams: {}, replaceUrl: true })]);
    expect(triagemService.listarTriagem).toHaveBeenCalledOnceWith([StatusProtocolo.AGUARDANDO_AUDITORIA], 0, 10, undefined, '');
  });

  it('trocar de aba volta para a página 1 e mantém busca e categoria', () => {
    criar({ pagina: '3', busca: 'ana', categoria: '3' });

    clicar('Exceções');

    expect(urlAtual()).toEqual({ aba: 'excecoes', busca: 'ana', categoria: '3' });
    expect(ultimaListagem()).toEqual([[StatusProtocolo.REVISAO_NECESSARIA], 0, 10, 3, 'ana']);
  });

  it('clicar de novo na aba atual recarrega a lista sem navegar', () => {
    criar();

    clicar('Fluxo Regular');

    expect(router.navigate).not.toHaveBeenCalled();
    expect(triagemService.listarTriagem).toHaveBeenCalledTimes(2);
  });

  it('mudar de página grava a página na URL, a partir de 1', () => {
    criar({ aba: 'excecoes' });

    clicar('Próxima');
    expect(urlAtual()).toEqual({ aba: 'excecoes', pagina: '2' });
    expect(ultimaListagem()[1]).toBe(1);

    clicar('Anterior');
    expect(urlAtual()).toEqual({ aba: 'excecoes' });
    expect(ultimaListagem()[1]).toBe(0);
  });

  it('todas as mudanças substituem a entrada do histórico do navegador', () => {
    criar();

    clicar('Próxima');
    clicar('Histórico');

    expect(navegacoesDaUrl().every((extras) => extras.replaceUrl === true)).toBeTrue();
  });

  it('trocar a categoria volta para a página 1', fakeAsync(() => {
    criar({ pagina: '3' });
    const select: HTMLSelectElement = fixture.nativeElement.querySelector('select');

    select.value = select.options[2].value;
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();

    expect(urlAtual()).toEqual({ categoria: '5' });
    expect(ultimaListagem()).toEqual([[StatusProtocolo.AGUARDANDO_AUDITORIA], 0, 10, 5, '']);
  }));

  it('a busca grava o termo sem espaços nas pontas e volta para a página 1, depois da pausa na digitação', fakeAsync(() => {
    criar({ pagina: '2' });
    tick();
    const input: HTMLInputElement = fixture.nativeElement.querySelector('input');

    input.value = ' maria ';
    input.dispatchEvent(new Event('input'));
    tick(299);
    expect(urlAtual()).toEqual({ pagina: '2' });

    tick(1);
    fixture.detectChanges();
    expect(urlAtual()).toEqual({ busca: 'maria' });
    expect(ultimaListagem()).toEqual([[StatusProtocolo.AGUARDANDO_AUDITORIA], 0, 10, undefined, 'maria']);
    expect(input.value).toBe(' maria ');
  }));

  it('não refaz a busca quando o termo só ganha espaços nas pontas', fakeAsync(() => {
    criar({ busca: 'maria', pagina: '2' });
    tick();
    const input: HTMLInputElement = fixture.nativeElement.querySelector('input');

    input.value = 'maria ';
    input.dispatchEvent(new Event('input'));
    tick(300);

    expect(router.navigate).not.toHaveBeenCalled();
    expect(triagemService.listarTriagem).toHaveBeenCalledTimes(1);
  }));

  it('limita o tamanho do campo de busca', () => {
    criar();

    expect(fixture.nativeElement.querySelector('input').getAttribute('maxlength')).toBe('100');
  });

  it('abrir um protocolo repassa o estado da fila', () => {
    criar({ aba: 'excecoes', pagina: '2', busca: 'joao', categoria: '5' });

    (fixture.nativeElement.querySelector('tbody tr') as HTMLElement).click();

    expect(router.navigate).toHaveBeenCalledWith(['/coordenacao/protocolos', 11], {
      queryParams: { aba: 'excecoes', pagina: '2', busca: 'joao', categoria: '5' },
    });
  });

  it('abrir um protocolo sem filtros não leva parâmetros', () => {
    criar();

    (fixture.nativeElement.querySelector('tbody tr') as HTMLElement).click();

    expect(router.navigate).toHaveBeenCalledWith(['/coordenacao/protocolos', 1], { queryParams: {} });
  });

  describe('página que deixou de existir', () => {
    it('vai para a última página que existe e corrige a URL', () => {
      totalNoServidor = 20;
      criar({ aba: 'excecoes', pagina: '3', busca: 'ana' });

      expect(urlAtual()).toEqual({ aba: 'excecoes', pagina: '2', busca: 'ana' });
      expect(navegacoesDaUrl().every((extras) => extras.replaceUrl === true)).toBeTrue();
      expect(triagemService.listarTriagem.calls.allArgs().map((args) => args[1])).toEqual([2, 1]);
      expect(resumoPaginacao()).toBe('Página 2 de 2');
    });

    it('vai para a primeira página quando a página pedida está muito além do total', () => {
      totalNoServidor = 5;
      criar({ pagina: '999' });

      expect(urlAtual()).toEqual({});
      expect(resumoPaginacao()).toBe('Página 1 de 1');
    });

    it('fica na página 1 com a mensagem de fila vazia quando não sobrou nenhum protocolo', () => {
      totalNoServidor = 0;
      criar({ aba: 'historico', pagina: '4' });

      expect(urlAtual()).toEqual({ aba: 'historico' });
      expect(triagemService.listarTriagem.calls.allArgs().map((args) => args[1])).toEqual([3, 0]);
      expect(fixture.nativeElement.textContent).toContain('Nenhum protocolo nesta fila.');
    });

    it('mostra a página 1 vazia sem recarregar de novo', () => {
      totalNoServidor = 0;
      criar();

      expect(triagemService.listarTriagem).toHaveBeenCalledTimes(1);
      expect(router.navigate).not.toHaveBeenCalled();
    });
  });

  describe('categoria da URL', () => {
    it('descarta a categoria que não está entre as ativas e volta para a página 1', () => {
      criar({ aba: 'excecoes', pagina: '2', categoria: '99' });

      expect(urlAtual()).toEqual({ aba: 'excecoes' });
      expect(ultimaListagem()).toEqual([[StatusProtocolo.REVISAO_NECESSARIA], 0, 10, undefined, '']);
    });

    it('descarta a categoria quando as categorias chegam depois da primeira listagem', () => {
      const categorias$ = new Subject<CategoriaResponse[]>();
      categoriaService.listarAtivas.and.returnValue(categorias$ as Observable<CategoriaResponse[]>);
      criar({ categoria: '99', busca: 'ana' });
      expect(ultimaListagem()).toEqual([[StatusProtocolo.AGUARDANDO_AUDITORIA], 0, 10, 99, 'ana']);

      categorias$.next(CATEGORIAS);

      expect(urlAtual()).toEqual({ busca: 'ana' });
      expect(ultimaListagem()).toEqual([[StatusProtocolo.AGUARDANDO_AUDITORIA], 0, 10, undefined, 'ana']);
    });

    it('mantém a categoria ativa e a mostra selecionada', fakeAsync(() => {
      criar({ categoria: '5' });
      tick();
      fixture.detectChanges();

      const select: HTMLSelectElement = fixture.nativeElement.querySelector('select');
      expect(select.options[select.selectedIndex].textContent?.trim()).toBe('Categoria 5');
      expect(router.navigate).not.toHaveBeenCalled();
    }));
  });
});
