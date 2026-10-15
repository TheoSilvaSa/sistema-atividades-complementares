const RETICENCIAS = '…';

export function quebrarRotulo(rotulo: string, caracteresPorLinha = 28, maximoLinhas = 2): string[] {
  const linhas: string[] = [];
  let atual = '';
  for (const palavra of rotulo.trim().split(/\s+/)) {
    const candidata = atual ? `${atual} ${palavra}` : palavra;
    if (candidata.length <= caracteresPorLinha || !atual) {
      atual = candidata;
    } else {
      linhas.push(atual);
      atual = palavra;
    }
  }
  if (atual) {
    linhas.push(atual);
  }

  const visiveis = linhas.slice(0, maximoLinhas).map((linha) => abreviar(linha, caracteresPorLinha));
  if (linhas.length > maximoLinhas) {
    visiveis[maximoLinhas - 1] = abreviar(`${visiveis[maximoLinhas - 1]}${RETICENCIAS}`, caracteresPorLinha);
  }
  return visiveis;
}

function abreviar(linha: string, limite: number): string {
  if (linha.length <= limite) {
    return linha;
  }
  return `${linha.slice(0, limite - 1).trimEnd()}${RETICENCIAS}`;
}
