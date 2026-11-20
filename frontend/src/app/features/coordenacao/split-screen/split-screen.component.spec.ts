import { HttpErrorResponse } from '@angular/common/http';
import { WritableSignal } from '@angular/core';
import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { ActivatedRoute, Params, Router, convertToParamMap } from '@angular/router';
import { Subject, of, throwError } from 'rxjs';

import { ProtocoloResponse, SplitScreenResponse, SugestaoAproveitamentoResponse } from '../../../core/models/dto';
import { MotivoRevisao, StatusPreliminarSugestao, StatusProtocolo } from '../../../core/models/enums';
import { CODIGO_DECISAO_CONCORRENTE, CODIGO_PROTOCOLO_JA_FINALIZADO } from '../../../core/models/problem-detail';
import { CategoriaService } from '../../../core/services/categoria.service';
import { ExtratoService } from '../../../core/services/extrato.service';
import { NotificationService } from '../../../core/services/notification.service';
import { TriagemService } from '../../../core/services/triagem.service';
import { SplitScreenComponent } from './split-screen.component';

const DADOS: SplitScreenResponse = {
  protocoloId: 10,
  presignedUrl: 'about:blank',
  alunoNome: 'Théo Silva',
  alunoId: 7,
  categoriaId: 3,
  categoriaNome: 'Monitoria',
  status: StatusProtocolo.AGUARDANDO_AUDITORIA,
  motivoRevisao: null,
  nomeAlunoDetectado: 'Théo Silva',
  confiancaNome: 98,
  cargaHorariaDetectada: 20,
  confiancaCargaHoraria: 95,
  dataEvento: '2026-05-10',
  confiancaDataEvento: 90,
  confiancaOcr: 93,
  cargaHorariaAproveitada: null,
  dataAtualizacao: '2026-10-06T12:00:00Z',
  justificativaDecisao: null,
  avaliadoPorNome: null,
};

const URL_PDF = `${location.origin}/__comprovantes__/certificado.pdf?X-Amz-Signature=abc123`;
const URL_IMAGEM = `${location.origin}/__comprovantes__/certificado.png?X-Amz-Signature=abc123`;

describe('SplitScreenComponent', () => {
  let fixture: ComponentFixture<SplitScreenComponent>;
  let extratoService: jasmine.SpyObj<ExtratoService>;
  let triagemService: jasmine.SpyObj<TriagemService>;
  let parametrosDaUrl: Params;

  beforeEach(() => {
    parametrosDaUrl = {};
    triagemService = jasmine.createSpyObj<TriagemService>('TriagemService', ['splitScreen', 'renovarUrlDocumento', 'simularRecalculo', 'decidir']);
    const categoriaService = jasmine.createSpyObj<CategoriaService>('CategoriaService', ['listarAtivas']);
    categoriaService.listarAtivas.and.returnValue(of([]));
    extratoService = jasmine.createSpyObj<ExtratoService>('ExtratoService', ['baixarExtratoDoAluno', 'baixarExtratoDoAlunoCsv']);

    TestBed.configureTestingModule({
      imports: [SplitScreenComponent],
      providers: [
        { provide: TriagemService, useValue: triagemService },
        { provide: CategoriaService, useValue: categoriaService },
        { provide: ExtratoService, useValue: extratoService },
        { provide: NotificationService, useValue: jasmine.createSpyObj('NotificationService', ['sucesso', 'erro']) },
        { provide: Router, useValue: jasmine.createSpyObj('Router', ['navigate']) },
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              paramMap: convertToParamMap({ id: '10' }),
              get queryParams() {
                return parametrosDaUrl;
              },
            },
          },
        },
      ],
    });
    criar();
  });

  afterEach(() => fixture.nativeElement.remove());

  function criar(dados: SplitScreenResponse = DADOS): void {
    fixture?.nativeElement.remove();
    triagemService.splitScreen.and.returnValue(of(dados));
    fixture = TestBed.createComponent(SplitScreenComponent);
    document.body.appendChild(fixture.nativeElement);
    fixture.detectChanges();
  }

  function elemento<T extends HTMLElement>(seletor: string): T | null {
    return fixture.nativeElement.querySelector(seletor);
  }

  function botaoExpandir(): HTMLButtonElement {
    return elemento<HTMLButtonElement>('[data-testid="expandir-documento"]')!;
  }

  function iframeDaJanela(): HTMLIFrameElement | null {
    return elemento('[role="dialog"] iframe');
  }

  function expandir(): void {
    botaoExpandir().click();
    fixture.detectChanges();
  }

  function botao(testId = 'extrato-aluno'): HTMLButtonElement {
    return fixture.debugElement.query(By.css(`[data-testid="${testId}"]`)).nativeElement;
  }

  it('baixa o extrato do aluno do protocolo pelo atalho da auditoria', () => {
    const download = new Subject<void>();
    extratoService.baixarExtratoDoAluno.and.returnValue(download);

    botao().click();
    fixture.detectChanges();

    expect(extratoService.baixarExtratoDoAluno).toHaveBeenCalledOnceWith(DADOS.alunoId);
    expect(botao().disabled).toBeTrue();
    expect(botao().textContent?.trim()).toBe('Gerando…');

    download.complete();
    fixture.detectChanges();

    expect(botao().disabled).toBeFalse();
    expect(botao().textContent?.trim()).toBe('Extrato PDF');
  });

  it('baixa o extrato CSV do aluno do protocolo e bloqueia os dois botões até terminar', () => {
    const download = new Subject<void>();
    extratoService.baixarExtratoDoAlunoCsv.and.returnValue(download);

    botao('extrato-aluno-csv').click();
    fixture.detectChanges();

    expect(extratoService.baixarExtratoDoAlunoCsv).toHaveBeenCalledOnceWith(DADOS.alunoId);
    expect(extratoService.baixarExtratoDoAluno).not.toHaveBeenCalled();
    expect(botao('extrato-aluno-csv').textContent?.trim()).toBe('Gerando…');
    expect(botao('extrato-aluno-csv').disabled).toBeTrue();
    expect(botao().disabled).toBeTrue();

    download.error(new Error('falhou'));
    fixture.detectChanges();

    expect(botao('extrato-aluno-csv').disabled).toBeFalse();
    expect(botao('extrato-aluno-csv').textContent?.trim()).toBe('Extrato CSV');
    expect(botao().disabled).toBeFalse();
  });

  it('mostra o saldo da categoria na simulação, ou "Sem limite" quando a categoria não tem teto', () => {
    const sugestao = (fixture.componentInstance as unknown as { sugestao: WritableSignal<SugestaoAproveitamentoResponse | null> }).sugestao;
    const resposta: SugestaoAproveitamentoResponse = {
      horasAproveitaveisSugeridas: 2,
      statusPreliminar: StatusPreliminarSugestao.SUGERIDO_APROVADO,
      saldoRestanteCategoria: 18,
      saldoRestanteCurso: 98,
    };
    const saldo = () => (fixture.debugElement.query(By.css('[data-testid="saldo-categoria"]')).nativeElement as HTMLElement).textContent;

    sugestao.set(resposta);
    fixture.detectChanges();
    expect(saldo()).toContain('18h');

    sugestao.set({ ...resposta, saldoRestanteCategoria: null });
    fixture.detectChanges();
    expect(saldo()).toContain('Sem limite');
    expect(saldo()).not.toContain('null');
  });

  describe('recusa da decisão', () => {
    const MENSAGEM_CONCORRENCIA = 'Este certificado acabou de ser decidido por outro coordenador. Recarregue a página.';
    const MENSAGEM_FINALIZADO = 'Protocolo já finalizado não permite novas decisões.';

    function recusa(status: number, detail: string, codigo?: string): HttpErrorResponse {
      return new HttpErrorResponse({ status, error: { status, detail, codigo } });
    }

    function botaoDecisao(texto: string): HTMLButtonElement {
      return Array.from(fixture.nativeElement.querySelectorAll('button') as NodeListOf<HTMLButtonElement>).find(
        (b) => b.textContent?.trim() === texto,
      )!;
    }

    function clicarDecisao(texto: string): void {
      botaoDecisao(texto).click();
      fixture.detectChanges();
    }

    function aviso(): HTMLElement | null {
      return elemento('[data-testid="aviso-decisao"]');
    }

    function clicarRecarregar(): void {
      elemento<HTMLButtonElement>('[data-testid="recarregar-protocolo"]')!.click();
      fixture.detectChanges();
    }

    [
      { caso: 'decisão concorrente (409)', erro: recusa(409, MENSAGEM_CONCORRENCIA, CODIGO_DECISAO_CONCORRENTE), mensagem: MENSAGEM_CONCORRENCIA },
      { caso: 'protocolo já finalizado (422)', erro: recusa(422, MENSAGEM_FINALIZADO, CODIGO_PROTOCOLO_JA_FINALIZADO), mensagem: MENSAGEM_FINALIZADO },
    ].forEach(({ caso, erro, mensagem }) => {
      it(`mostra o aviso e bloqueia os botões em ${caso}, sem sair da tela`, () => {
        triagemService.decidir.and.returnValue(throwError(() => erro));

        clicarDecisao('Aprovar');

        expect(aviso()!.getAttribute('role')).toBe('alert');
        expect(aviso()!.textContent).toContain(mensagem);
        expect(botaoDecisao('Aprovar').disabled).toBeTrue();
        expect(botaoDecisao('Rejeitar').disabled).toBeTrue();
        expect(botaoDecisao('Cancelar').disabled).toBeTrue();
        expect(TestBed.inject(Router).navigate).not.toHaveBeenCalled();
        expect(TestBed.inject(NotificationService).erro).not.toHaveBeenCalled();
      });
    });

    it('mostra o mesmo aviso quando a recusa vem do Cancelar', () => {
      triagemService.decidir.and.returnValue(throwError(() => recusa(422, MENSAGEM_FINALIZADO, CODIGO_PROTOCOLO_JA_FINALIZADO)));

      clicarDecisao('Cancelar');

      expect(aviso()!.textContent).toContain(MENSAGEM_FINALIZADO);
    });

    it('não mostra o aviso em outros erros e libera os botões', () => {
      triagemService.decidir.and.returnValue(throwError(() => recusa(500, 'Erro interno inesperado.')));

      clicarDecisao('Aprovar');

      expect(aviso()).toBeNull();
      expect(botaoDecisao('Aprovar').disabled).toBeFalse();
    });

    it('ao recarregar, mostra o protocolo como ficou e tira o aviso', () => {
      triagemService.decidir.and.returnValue(throwError(() => recusa(409, MENSAGEM_CONCORRENCIA, CODIGO_DECISAO_CONCORRENTE)));
      clicarDecisao('Aprovar');
      triagemService.splitScreen.and.returnValue(
        of({ ...DADOS, status: StatusProtocolo.REJEITADO, avaliadoPorNome: 'Outra Coordenação', cargaHorariaAproveitada: 0 }),
      );

      clicarRecarregar();

      expect(triagemService.splitScreen).toHaveBeenCalledTimes(2);
      expect(aviso()).toBeNull();
      expect(fixture.nativeElement.textContent).toContain('Protocolo finalizado');
      expect(fixture.nativeElement.textContent).toContain('Outra Coordenação');
      expect(botaoDecisao('Aprovar')).toBeUndefined();
    });

    it('mantém o aviso se a recarga falhar, permitindo tentar de novo', () => {
      triagemService.decidir.and.returnValue(throwError(() => recusa(409, MENSAGEM_CONCORRENCIA, CODIGO_DECISAO_CONCORRENTE)));
      clicarDecisao('Aprovar');
      triagemService.splitScreen.and.returnValue(throwError(() => new HttpErrorResponse({ status: 500 })));

      clicarRecarregar();

      expect(aviso()).not.toBeNull();
      expect(elemento<HTMLButtonElement>('[data-testid="recarregar-protocolo"]')!.disabled).toBeFalse();
    });
  });

  describe('volta para a fila', () => {
    const FILA = { aba: 'excecoes', pagina: '2', busca: 'joao', categoria: '5' };

    function clicar(texto: string): void {
      const botoes = Array.from(fixture.nativeElement.querySelectorAll('button') as NodeListOf<HTMLButtonElement>);
      botoes.find((b) => b.textContent?.trim().endsWith(texto))!.click();
      fixture.detectChanges();
    }

    function abrirComParametros(params: Params, dados: SplitScreenResponse = DADOS): void {
      parametrosDaUrl = params;
      criar(dados);
    }

    function destinoDaVolta(): unknown[] {
      return (TestBed.inject(Router).navigate as jasmine.Spy).calls.mostRecent().args;
    }

    beforeEach(() => triagemService.decidir.and.returnValue(of({} as ProtocoloResponse)));

    for (const acao of ['Voltar para a fila', 'Cancelar', 'Aprovar']) {
      it(`"${acao}" volta para a mesma aba, página, busca e categoria`, () => {
        abrirComParametros(FILA);

        clicar(acao);

        expect(destinoDaVolta()).toEqual([['/coordenacao/triagem'], { queryParams: FILA }]);
      });
    }

    it('"Rejeitar" volta para a mesma aba, página, busca e categoria', () => {
      abrirComParametros(FILA);
      fixture.componentInstance['justificativa'] = 'Documento ilegível';

      clicar('Rejeitar');

      expect(triagemService.decidir).toHaveBeenCalled();
      expect(destinoDaVolta()).toEqual([['/coordenacao/triagem'], { queryParams: FILA }]);
    });

    it('no protocolo já decidido, "Voltar para a fila" volta para o histórico na mesma página', () => {
      abrirComParametros({ aba: 'historico', pagina: '3' }, { ...DADOS, status: StatusProtocolo.APROVADO });

      clicar('Voltar para a fila');

      expect(destinoDaVolta()).toEqual([['/coordenacao/triagem'], { queryParams: { aba: 'historico', pagina: '3' } }]);
    });

    it('no acesso direto, sem parâmetros, volta para a triagem sem filtros', () => {
      clicar('Voltar para a fila');

      expect(destinoDaVolta()).toEqual([['/coordenacao/triagem'], { queryParams: {} }]);
    });

    it('repassa só os quatro parâmetros da fila, sem valores inválidos', () => {
      abrirComParametros({ aba: 'excecoes', pagina: 'abc', categoria: '5', outro: 'x', returnUrl: '/admin' });

      clicar('Cancelar');

      expect(destinoDaVolta()).toEqual([['/coordenacao/triagem'], { queryParams: { aba: 'excecoes', categoria: '5' } }]);
    });

    it('depois de recarregar um protocolo decidido por outro coordenador, volta para a mesma fila', () => {
      abrirComParametros(FILA);
      triagemService.decidir.and.returnValue(
        throwError(() => new HttpErrorResponse({ status: 409, error: { status: 409, detail: 'x', codigo: CODIGO_DECISAO_CONCORRENTE } })),
      );
      clicar('Aprovar');
      expect(TestBed.inject(Router).navigate).not.toHaveBeenCalled();
      triagemService.splitScreen.and.returnValue(of({ ...DADOS, status: StatusProtocolo.APROVADO }));

      clicar('Recarregar');
      clicar('Voltar para a fila');

      expect(destinoDaVolta()).toEqual([['/coordenacao/triagem'], { queryParams: FILA }]);
    });
  });

  describe('nome do aluno', () => {
    function nomeDetectado(): HTMLElement {
      return elemento<HTMLElement>('[data-testid="nome-detectado"]')!;
    }

    it('mostra o nome do cadastro abaixo do nome detectado, sem destaque quando não há divergência', () => {
      expect(elemento('[data-testid="nome-cadastro"]')?.textContent?.trim()).toBe(DADOS.alunoNome);
      expect(nomeDetectado().textContent?.trim()).toBe('Théo Silva');
      expect(nomeDetectado().classList).not.toContain('bg-amber-100');
      expect(nomeDetectado().getAttribute('title')).toBeNull();
    });

    it('destaca o nome detectado quando o motivo da revisão é divergência de dados do aluno', () => {
      criar({
        ...DADOS,
        alunoNome: 'Gabriel Cândido Ribeiro da Silva',
        nomeAlunoDetectado: 'Theo Silva',
        status: StatusProtocolo.REVISAO_NECESSARIA,
        motivoRevisao: MotivoRevisao.DIVERGENCIA_DADOS_ALUNO,
      });

      expect(nomeDetectado().classList).toContain('bg-amber-100');
      expect(nomeDetectado().getAttribute('title')).toBe('Não confere com o nome do cadastro');
      expect(elemento('[data-testid="nome-cadastro"]')?.textContent?.trim()).toBe('Gabriel Cândido Ribeiro da Silva');
    });

    it('não destaca o nome detectado por outros motivos de revisão', () => {
      criar({ ...DADOS, status: StatusProtocolo.REVISAO_NECESSARIA, motivoRevisao: MotivoRevisao.BAIXA_CONFIANCA_OCR });

      expect(nomeDetectado().classList).not.toContain('bg-amber-100');
    });
  });

  describe('iframe do documento original', () => {
    function iframeDaTela(): HTMLIFrameElement {
      return elemento<HTMLIFrameElement>('iframe[title="Documento do certificado"]')!;
    }

    function digitar(seletor: string, valor: string): void {
      const campo = elemento<HTMLInputElement | HTMLTextAreaElement>(seletor)!;
      campo.value = valor;
      campo.dispatchEvent(new Event('input'));
      fixture.detectChanges();
    }

    function documentoUrlSeguro(): unknown {
      return (fixture.componentInstance as unknown as { documentoUrlSeguro: () => unknown }).documentoUrlSeguro();
    }

    it('não recarrega ao digitar na justificativa ou na carga horária', () => {
      const iframe = iframeDaTela();
      const urlAntes = documentoUrlSeguro();
      const gravacoesSrc = spyOnProperty(iframe, 'src', 'set').and.callThrough();

      digitar('#justificativa', 'C');
      digitar('#justificativa', 'Conferido');
      digitar('#carga', '2');
      digitar('#carga', '24');

      expect(gravacoesSrc).not.toHaveBeenCalled();
      expect(iframeDaTela()).toBe(iframe);
      expect(iframe.src).toBe(DADOS.presignedUrl);
      expect(documentoUrlSeguro()).toBe(urlAntes);
    });

    it('não recarrega ao abrir e fechar o documento expandido', () => {
      triagemService.renovarUrlDocumento.and.returnValue(of('about:blank#url-nova'));
      const gravacoesSrc = spyOnProperty(iframeDaTela(), 'src', 'set').and.callThrough();

      expandir();
      elemento<HTMLButtonElement>('[data-testid="visualizador-fechar"]')!.click();
      fixture.detectChanges();

      expect(gravacoesSrc).not.toHaveBeenCalled();
    });

    it('troca o src só quando os dados trazem outra URL', () => {
      const urlNova = 'about:blank#outra-url';
      const dados = (fixture.componentInstance as unknown as { dados: WritableSignal<SplitScreenResponse | null> }).dados;
      const iframe = iframeDaTela();
      const gravacoesSrc = spyOnProperty(iframe, 'src', 'set').and.callThrough();

      dados.set({ ...DADOS, presignedUrl: urlNova });
      fixture.detectChanges();
      fixture.detectChanges();

      expect(gravacoesSrc).toHaveBeenCalledTimes(1);
      expect(String(gravacoesSrc.calls.mostRecent().args[0])).toBe(urlNova);
      expect(iframeDaTela().src).toBe(urlNova);
    });

    it('abre o PDF sem painel lateral, ajustado à largura e sem a barra de ferramentas', () => {
      criar({ ...DADOS, presignedUrl: URL_PDF });

      expect(iframeDaTela().src).toBe(`${URL_PDF}#toolbar=0&navpanes=0&view=FitH&pagemode=none&zoom=page-width`);
    });

    it('não altera a URL de imagem', () => {
      criar({ ...DADOS, presignedUrl: URL_IMAGEM });

      expect(iframeDaTela().src).toBe(URL_IMAGEM);
    });
  });

  describe('documento expandido', () => {
    const URL_NOVA = 'about:blank#url-nova';

    it('abre a janela com indicador enquanto busca uma URL nova e usa só ela no iframe da janela', () => {
      const renovacao = new Subject<string>();
      triagemService.renovarUrlDocumento.and.returnValue(renovacao);

      expandir();

      expect(triagemService.renovarUrlDocumento).toHaveBeenCalledOnceWith(DADOS.protocoloId);
      expect(elemento('[role="dialog"]')!.textContent).toContain('Carregando documento...');
      expect(iframeDaJanela()).toBeNull();

      renovacao.next(URL_NOVA);
      fixture.detectChanges();

      expect(iframeDaJanela()!.src).toBe(URL_NOVA);
      expect(elemento<HTMLIFrameElement>('iframe[title="Documento do certificado"]')!.src).toBe(DADOS.presignedUrl);
      expect(triagemService.splitScreen).toHaveBeenCalledTimes(1);
    });

    it('abre o PDF sem painel lateral e ajustado à largura, mantendo a barra de ferramentas', () => {
      triagemService.renovarUrlDocumento.and.returnValue(of(URL_PDF));

      expandir();

      expect(iframeDaJanela()!.src).toBe(`${URL_PDF}#navpanes=0&view=FitH&pagemode=none&zoom=page-width`);
    });

    it('não altera a URL de imagem na janela', () => {
      triagemService.renovarUrlDocumento.and.returnValue(of(URL_IMAGEM));

      expandir();

      expect(iframeDaJanela()!.src).toBe(URL_IMAGEM);
    });

    it('busca uma URL nova a cada abertura', () => {
      triagemService.renovarUrlDocumento.and.returnValue(of(URL_NOVA));

      expandir();
      elemento<HTMLButtonElement>('[data-testid="visualizador-fechar"]')!.click();
      fixture.detectChanges();
      expandir();

      expect(triagemService.renovarUrlDocumento).toHaveBeenCalledTimes(2);
    });

    it('fecha pelo botão "Fechar" e devolve o foco ao botão "Expandir"', () => {
      triagemService.renovarUrlDocumento.and.returnValue(of(URL_NOVA));
      botaoExpandir().focus();
      expandir();
      expect(document.activeElement).toBe(elemento('[role="dialog"]'));

      elemento<HTMLButtonElement>('[data-testid="visualizador-fechar"]')!.click();
      fixture.detectChanges();

      expect(elemento('[role="dialog"]')).toBeNull();
      expect(document.activeElement).toBe(botaoExpandir());
    });

    it('fecha pela tecla Esc', () => {
      triagemService.renovarUrlDocumento.and.returnValue(of(URL_NOVA));
      expandir();

      elemento('[role="dialog"]')!.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
      fixture.detectChanges();

      expect(elemento('[role="dialog"]')).toBeNull();
    });

    it('fecha pelo clique no fundo escurecido', () => {
      triagemService.renovarUrlDocumento.and.returnValue(of(URL_NOVA));
      expandir();

      elemento('[data-testid="visualizador-fundo"]')!.click();
      fixture.detectChanges();

      expect(elemento('[role="dialog"]')).toBeNull();
    });

    it('cancela a busca da URL ao fechar antes da resposta', () => {
      const renovacao = new Subject<string>();
      triagemService.renovarUrlDocumento.and.returnValue(renovacao);
      expandir();

      elemento<HTMLButtonElement>('[data-testid="visualizador-fechar"]')!.click();
      fixture.detectChanges();

      expect(renovacao.observed).toBeFalse();
    });

    it('mostra mensagem de erro quando a URL não pode ser obtida e permite fechar', () => {
      triagemService.renovarUrlDocumento.and.returnValue(throwError(() => new Error('falhou')));
      expandir();

      expect(elemento('[role="alert"]')!.textContent).toContain('Não foi possível carregar o documento.');
      expect(iframeDaJanela()).toBeNull();

      elemento<HTMLButtonElement>('[data-testid="visualizador-fechar"]')!.click();
      fixture.detectChanges();

      expect(elemento('[role="dialog"]')).toBeNull();
    });

    it('preserva categoria, carga horária, justificativa e simulação ao fechar a janela', fakeAsync(() => {
      criar();
      tick();
      const sugestao: SugestaoAproveitamentoResponse = {
        horasAproveitaveisSugeridas: 12,
        statusPreliminar: StatusPreliminarSugestao.SUGERIDO_APROVADO,
        saldoRestanteCategoria: 18,
        saldoRestanteCurso: 98,
      };
      triagemService.simularRecalculo.and.returnValue(of(sugestao));
      triagemService.renovarUrlDocumento.and.returnValue(of(URL_NOVA));

      const carga = elemento<HTMLInputElement>('#carga')!;
      carga.value = '24';
      carga.dispatchEvent(new Event('input'));
      const justificativa = elemento<HTMLTextAreaElement>('#justificativa')!;
      justificativa.value = 'Conferido no documento ampliado';
      justificativa.dispatchEvent(new Event('input'));
      fixture.detectChanges();
      Array.from(fixture.nativeElement.querySelectorAll('button') as NodeListOf<HTMLButtonElement>)
        .find((b) => b.textContent?.includes('Simular recálculo'))!
        .click();
      fixture.detectChanges();
      expect(triagemService.simularRecalculo).toHaveBeenCalledOnceWith(DADOS.protocoloId, {
        categoriaId: DADOS.categoriaId,
        cargaHorariaDeclarada: 24,
      });

      expandir();
      elemento<HTMLButtonElement>('[data-testid="visualizador-fechar"]')!.click();
      fixture.detectChanges();
      tick();

      const componente = fixture.componentInstance as unknown as {
        categoriaSelecionada: number | null;
        cargaHorariaEditavel: number | null;
        justificativa: string;
      };
      expect(componente.categoriaSelecionada).toBe(DADOS.categoriaId);
      expect(componente.cargaHorariaEditavel).toBe(24);
      expect(componente.justificativa).toBe('Conferido no documento ampliado');
      expect(elemento<HTMLInputElement>('#carga')!.value).toBe('24');
      expect(elemento<HTMLTextAreaElement>('#justificativa')!.value).toBe('Conferido no documento ampliado');
      expect(elemento('[data-testid="saldo-categoria"]')!.textContent).toContain('18h');
      expect(fixture.nativeElement.textContent).toContain('12h');
    }));

    it('também está disponível em protocolo já decidido (somente leitura)', () => {
      criar({ ...DADOS, status: StatusProtocolo.APROVADO, cargaHorariaAproveitada: 20, avaliadoPorNome: 'Coordenação' });
      triagemService.renovarUrlDocumento.and.returnValue(of(URL_NOVA));

      expect(fixture.nativeElement.textContent).toContain('Protocolo finalizado');
      expandir();

      expect(iframeDaJanela()!.src).toBe(URL_NOVA);
    });
  });
});
