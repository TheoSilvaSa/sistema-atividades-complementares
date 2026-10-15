import { quebrarRotulo } from './rotulo-grafico.util';

describe('quebrarRotulo', () => {
  it('mantém em uma linha o rótulo curto', () => {
    expect(quebrarRotulo('Monitoria Acadêmica')).toEqual(['Monitoria Acadêmica']);
  });

  it('quebra entre palavras sem passar do limite de caracteres por linha', () => {
    expect(quebrarRotulo('Acessibilidade e Inclusão (Libras/Braille)')).toEqual([
      'Acessibilidade e Inclusão',
      '(Libras/Braille)',
    ]);
  });

  it('abrevia com reticências no fim quando passa do número de linhas', () => {
    const linhas = quebrarRotulo('Participação em Projeto de Pesquisa / Iniciação Científica');

    expect(linhas).toEqual(['Participação em Projeto de', 'Pesquisa / Iniciação…']);
    expect(linhas.every((linha) => linha.length <= 28)).toBeTrue();
  });

  it('abrevia no fim uma palavra maior que a linha', () => {
    const [linha] = quebrarRotulo('A'.repeat(40));

    expect(linha).toBe(`${'A'.repeat(27)}…`);
  });
});
