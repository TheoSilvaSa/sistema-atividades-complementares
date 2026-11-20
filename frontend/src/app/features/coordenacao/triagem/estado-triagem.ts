import { Params } from '@angular/router';

export type AbaTriagem = 'REGULAR' | 'EXCECOES' | 'HISTORICO';

/** Estado da fila guardado na URL. A página é contada a partir de 0 aqui e a partir de 1 na URL. */
export interface EstadoTriagem {
  aba: AbaTriagem;
  pagina: number;
  busca: string;
  categoria: number | undefined;
}

export const TAMANHO_MAXIMO_BUSCA = 100;

/** Maior página aceita pelo Pageable do Spring (int), contada a partir de 1. */
const PAGINA_MAXIMA = 2_147_483_647;

const ABA_POR_PARAMETRO: Record<string, AbaTriagem> = {
  regular: 'REGULAR',
  excecoes: 'EXCECOES',
  historico: 'HISTORICO',
};

const PARAMETRO_POR_ABA: Record<AbaTriagem, string> = {
  REGULAR: 'regular',
  EXCECOES: 'excecoes',
  HISTORICO: 'historico',
};

export const ESTADO_INICIAL_TRIAGEM: EstadoTriagem = { aba: 'REGULAR', pagina: 0, busca: '', categoria: undefined };

export function normalizarBusca(termo: string): string {
  return termo.trim().slice(0, TAMANHO_MAXIMO_BUSCA).trim();
}

function inteiroPositivo(valor: unknown, maximo: number): number | undefined {
  if (typeof valor !== 'string' || !/^\d+$/.test(valor)) {
    return undefined;
  }
  const numero = Number(valor);
  return numero >= 1 && numero <= maximo ? numero : undefined;
}

/** Valores inválidos ou repetidos na URL voltam ao padrão: aba regular, página 1, sem busca e sem categoria. */
export function lerEstadoTriagem(params: Params): EstadoTriagem {
  const aba = typeof params['aba'] === 'string' ? ABA_POR_PARAMETRO[params['aba']] : undefined;
  const pagina = inteiroPositivo(params['pagina'], PAGINA_MAXIMA);
  const busca = typeof params['busca'] === 'string' ? normalizarBusca(params['busca']) : '';
  return {
    aba: aba ?? 'REGULAR',
    pagina: pagina === undefined ? 0 : pagina - 1,
    busca,
    categoria: inteiroPositivo(params['categoria'], Number.MAX_SAFE_INTEGER),
  };
}

/** Omite os valores padrão, para a URL da fila sem filtros continuar sendo /coordenacao/triagem. */
export function parametrosDoEstadoTriagem(estado: EstadoTriagem): Params {
  const params: Params = {};
  if (estado.aba !== 'REGULAR') {
    params['aba'] = PARAMETRO_POR_ABA[estado.aba];
  }
  if (estado.pagina > 0) {
    params['pagina'] = String(estado.pagina + 1);
  }
  if (estado.busca) {
    params['busca'] = estado.busca;
  }
  if (estado.categoria !== undefined) {
    params['categoria'] = String(estado.categoria);
  }
  return params;
}

/** Repassa à auditoria e de volta à fila só os quatro parâmetros da triagem, já validados. */
export function parametrosDaFila(params: Params): Params {
  return parametrosDoEstadoTriagem(lerEstadoTriagem(params));
}

export function mesmosParametros(a: Params, b: Params): boolean {
  const chavesA = Object.keys(a);
  return (
    chavesA.length === Object.keys(b).length &&
    chavesA.every((chave) => JSON.stringify(a[chave]) === JSON.stringify(b[chave]))
  );
}
