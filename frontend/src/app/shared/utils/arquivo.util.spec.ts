import { nomeArquivoDoContentDisposition } from './arquivo.util';

describe('nomeArquivoDoContentDisposition', () => {
  it('lê o filename entre aspas', () => {
    expect(nomeArquivoDoContentDisposition('attachment; filename="extrato-2024001-20261006.pdf"', 'padrao.pdf')).toBe(
      'extrato-2024001-20261006.pdf',
    );
  });

  it('prefere o filename* codificado em UTF-8', () => {
    expect(
      nomeArquivoDoContentDisposition(
        "attachment; filename=\"extrato.pdf\"; filename*=UTF-8''extrato-Th%C3%A9o.pdf",
        'padrao.pdf',
      ),
    ).toBe('extrato-Théo.pdf');
  });

  it('usa o nome padrão quando o cabeçalho falta ou não traz filename', () => {
    expect(nomeArquivoDoContentDisposition(null, 'padrao.pdf')).toBe('padrao.pdf');
    expect(nomeArquivoDoContentDisposition('attachment', 'padrao.pdf')).toBe('padrao.pdf');
  });
});
