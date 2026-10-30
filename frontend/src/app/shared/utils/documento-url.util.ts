export type ModoVisualizacaoDocumento = 'compacto' | 'completo';

/** Lidos pelo Chrome/Edge (navpanes, view, toolbar) e pelo pdf.js do Firefox (pagemode, zoom); cada
 * visualizador ignora os parâmetros do outro. O compacto esconde a barra do Chrome, que não cabe em
 * colunas estreitas e gera rolagem horizontal. */
const PARAMETROS_PDF_COMPLETO = 'navpanes=0&view=FitH&pagemode=none&zoom=page-width';
const PARAMETROS_PDF: Record<ModoVisualizacaoDocumento, string> = {
  completo: PARAMETROS_PDF_COMPLETO,
  compacto: `toolbar=0&${PARAMETROS_PDF_COMPLETO}`,
};

/** Acrescenta os parâmetros de abertura só em PDF. O fragmento não é enviado ao servidor, e o resto
 * da URL é mantido byte a byte para não invalidar a assinatura da presignedUrl. */
export function urlVisualizacaoDocumento(url: string, modo: ModoVisualizacaoDocumento): string {
  let caminho: string;
  try {
    caminho = new URL(url).pathname;
  } catch {
    return url;
  }
  if (!caminho.toLowerCase().endsWith('.pdf')) {
    return url;
  }
  return `${url.split('#')[0]}#${PARAMETROS_PDF[modo]}`;
}
