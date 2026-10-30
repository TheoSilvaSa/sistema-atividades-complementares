import { urlVisualizacaoDocumento } from './documento-url.util';

const QUERY_ASSINADA = '?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Credential=AKIA%2F20261030%2Fus-east-1&X-Amz-Signature=abc123';
const URL_PDF = `https://bucket.s3.us-east-1.amazonaws.com/a-processar/7f3c.pdf${QUERY_ASSINADA}`;

describe('urlVisualizacaoDocumento', () => {
  it('acrescenta ao PDF, no modo completo, os parâmetros sem esconder a barra de ferramentas', () => {
    expect(urlVisualizacaoDocumento(URL_PDF, 'completo')).toBe(
      `${URL_PDF}#navpanes=0&view=FitH&pagemode=none&zoom=page-width`,
    );
  });

  it('esconde a barra de ferramentas do PDF no modo compacto', () => {
    expect(urlVisualizacaoDocumento(URL_PDF, 'compacto')).toBe(
      `${URL_PDF}#toolbar=0&navpanes=0&view=FitH&pagemode=none&zoom=page-width`,
    );
  });

  it('nunca usa navpanes=1, que forçaria a barra de ferramentas no Chrome', () => {
    expect(urlVisualizacaoDocumento(URL_PDF, 'compacto')).not.toContain('navpanes=1');
    expect(urlVisualizacaoDocumento(URL_PDF, 'completo')).not.toContain('navpanes=1');
  });

  it('mantém a query assinada intacta, antes do fragmento', () => {
    const resultado = urlVisualizacaoDocumento(URL_PDF, 'completo');

    expect(resultado.startsWith(`${URL_PDF}#`)).toBeTrue();
    expect(resultado.split('#')).toHaveSize(2);
  });

  it('reconhece a extensão em maiúsculas e substitui um fragmento já existente', () => {
    const url = `https://bucket.s3.amazonaws.com/processados/2026/1/2_hash.PDF${QUERY_ASSINADA}#page=2`;

    expect(urlVisualizacaoDocumento(url, 'compacto')).toBe(
      `${url.split('#')[0]}#toolbar=0&navpanes=0&view=FitH&pagemode=none&zoom=page-width`,
    );
  });

  it('não altera imagens em nenhum modo', () => {
    for (const extensao of ['png', 'jpg', 'jpeg', 'PNG']) {
      const url = `https://bucket.s3.amazonaws.com/a-processar/7f3c.${extensao}${QUERY_ASSINADA}`;

      expect(urlVisualizacaoDocumento(url, 'completo')).toBe(url);
      expect(urlVisualizacaoDocumento(url, 'compacto')).toBe(url);
    }
  });

  it('não considera ".pdf" fora do caminho', () => {
    const url = `https://bucket.s3.amazonaws.com/a-processar/7f3c.png?nome=certificado.pdf`;

    expect(urlVisualizacaoDocumento(url, 'completo')).toBe(url);
  });

  it('devolve como veio a string vazia e a URL inválida', () => {
    expect(urlVisualizacaoDocumento('', 'completo')).toBe('');
    expect(urlVisualizacaoDocumento('certificado.pdf', 'compacto')).toBe('certificado.pdf');
  });
});
