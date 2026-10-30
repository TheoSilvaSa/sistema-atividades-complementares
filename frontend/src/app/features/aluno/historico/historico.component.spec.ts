import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { of } from 'rxjs';

import { ProtocoloResponse } from '../../../core/models/dto';
import { MotivoRevisao, StatusProtocolo } from '../../../core/models/enums';
import { CertificadoService } from '../../../core/services/certificado.service';
import { HistoricoComponent } from './historico.component';

function protocolo(sobrescrever: Partial<ProtocoloResponse>): ProtocoloResponse {
  return {
    id: 1,
    categoriaNome: 'Monitoria',
    status: StatusProtocolo.AGUARDANDO_AUDITORIA,
    motivoRevisao: null,
    cargaHorariaDeclarada: 20,
    cargaHorariaAproveitada: null,
    justificativaDecisao: null,
    dataEnvio: '2026-10-01T10:00:00',
    dataAtualizacao: '2026-10-01T10:00:00',
    ...sobrescrever,
  };
}

describe('HistoricoComponent', () => {
  let fixture: ComponentFixture<HistoricoComponent>;
  let certificadoService: jasmine.SpyObj<CertificadoService>;

  function renderizar(protocolos: ProtocoloResponse[]): void {
    certificadoService = jasmine.createSpyObj<CertificadoService>('CertificadoService', [
      'listarHistorico',
      'obterDocumento',
    ]);
    certificadoService.listarHistorico.and.returnValue(of(protocolos));

    TestBed.configureTestingModule({
      imports: [HistoricoComponent],
      providers: [{ provide: CertificadoService, useValue: certificadoService }],
    });
    fixture = TestBed.createComponent(HistoricoComponent);
    fixture.detectChanges();
  }

  function textoDe(testId: string): string[] {
    return fixture.debugElement
      .queryAll(By.css(`[data-testid="${testId}"]`))
      .map((elemento) => elemento.nativeElement.textContent.trim());
  }

  it('mostra "Em análise" sem expor o motivo interno da revisão', () => {
    renderizar([
      protocolo({ id: 1, status: StatusProtocolo.AGUARDANDO_AUDITORIA }),
      protocolo({ id: 2, status: StatusProtocolo.REVISAO_NECESSARIA, motivoRevisao: MotivoRevisao.BAIXA_CONFIANCA_OCR }),
      protocolo({ id: 3, status: StatusProtocolo.REVISAO_NECESSARIA, motivoRevisao: MotivoRevisao.TEXTRACT_INDISPONIVEL }),
    ]);

    expect(textoDe('status-protocolo')).toEqual(['Em análise', 'Em análise', 'Em análise']);
    expect(textoDe('mensagem-revisao')).toEqual([]);
    const texto: string = fixture.nativeElement.textContent;
    expect(texto).not.toContain('OCR');
    expect(texto).not.toContain('Motivo');
  });

  it('avisa quando o nome no certificado não confere com o cadastro', () => {
    renderizar([
      protocolo({ status: StatusProtocolo.REVISAO_NECESSARIA, motivoRevisao: MotivoRevisao.DIVERGENCIA_DADOS_ALUNO }),
    ]);

    expect(textoDe('mensagem-revisao')).toEqual(['O nome no certificado não confere com o seu cadastro.']);
  });

  it('mantém horas e parecer do certificado decidido, sem o motivo antigo da revisão', () => {
    renderizar([
      protocolo({
        id: 1,
        status: StatusProtocolo.APROVADO,
        motivoRevisao: MotivoRevisao.DIVERGENCIA_DADOS_ALUNO,
        cargaHorariaAproveitada: 15,
      }),
      protocolo({
        id: 2,
        status: StatusProtocolo.REJEITADO,
        motivoRevisao: MotivoRevisao.BAIXA_CONFIANCA_OCR,
        justificativaDecisao: 'Certificado ilegível.',
      }),
    ]);

    expect(textoDe('status-protocolo')).toEqual(['Aprovado', 'Rejeitado']);
    expect(textoDe('mensagem-revisao')).toEqual([]);
    const texto: string = fixture.nativeElement.textContent;
    expect(texto).toContain('15h');
    expect(texto).toContain('Certificado ilegível.');
  });

  describe('comprovante aberto', () => {
    const URL_PRIMEIRO = 'about:blank#primeiro';
    const URL_SEGUNDO = 'about:blank#segundo';

    beforeEach(() => {
      renderizar([protocolo({ id: 1 }), protocolo({ id: 2, categoriaNome: 'Projeto de Pesquisa' })]);
      certificadoService.obterDocumento.and.callFake((id: number) =>
        of({ presignedUrl: id === 1 ? URL_PRIMEIRO : URL_SEGUNDO }),
      );
    });

    function abrirComprovante(indice: number): void {
      const botoes = fixture.debugElement
        .queryAll(By.css('button'))
        .filter((botao) => botao.nativeElement.textContent.includes('Ver comprovante'));
      botoes[indice].nativeElement.click();
      fixture.detectChanges();
    }

    function iframe(): HTMLIFrameElement {
      return fixture.nativeElement.querySelector('iframe[title="Comprovante do certificado"]');
    }

    function fecharModal(): void {
      fixture.debugElement
        .queryAll(By.css('button'))
        .find((botao) => botao.nativeElement.textContent.trim() === 'Fechar')!
        .nativeElement.click();
      fixture.detectChanges();
    }

    it('não recarrega o comprovante em novas detecções de mudanças, como as do polling do sino', () => {
      abrirComprovante(0);
      const comprovante = iframe();
      const gravacoesSrc = spyOnProperty(comprovante, 'src', 'set').and.callThrough();

      fixture.detectChanges();
      fixture.detectChanges();
      comprovante.parentElement!.click();
      fixture.detectChanges();

      expect(gravacoesSrc).not.toHaveBeenCalled();
      expect(iframe()).toBe(comprovante);
      expect(comprovante.src).toBe(URL_PRIMEIRO);
    });

    it('carrega a URL do outro comprovante ao fechar e abrir outro', () => {
      abrirComprovante(0);
      expect(iframe().src).toBe(URL_PRIMEIRO);

      fecharModal();
      expect(iframe()).toBeNull();

      abrirComprovante(1);
      expect(certificadoService.obterDocumento).toHaveBeenCalledWith(2);
      expect(iframe().src).toBe(URL_SEGUNDO);
    });

    it('abre o PDF sem painel lateral e ajustado à largura, mantendo a barra de ferramentas', () => {
      const urlPdf = `${location.origin}/__comprovantes__/certificado.pdf?X-Amz-Signature=abc123`;
      certificadoService.obterDocumento.and.returnValue(of({ presignedUrl: urlPdf }));

      abrirComprovante(0);

      expect(iframe().src).toBe(`${urlPdf}#navpanes=0&view=FitH&pagemode=none&zoom=page-width`);
    });

    it('não altera a URL de imagem', () => {
      const urlImagem = `${location.origin}/__comprovantes__/certificado.jpg?X-Amz-Signature=abc123`;
      certificadoService.obterDocumento.and.returnValue(of({ presignedUrl: urlImagem }));

      abrirComprovante(0);

      expect(iframe().src).toBe(urlImagem);
    });
  });
});
