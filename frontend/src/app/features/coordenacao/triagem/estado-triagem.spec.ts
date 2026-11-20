import {
  ESTADO_INICIAL_TRIAGEM,
  TAMANHO_MAXIMO_BUSCA,
  lerEstadoTriagem,
  mesmosParametros,
  parametrosDaFila,
  parametrosDoEstadoTriagem,
} from './estado-triagem';

describe('estado da triagem na URL', () => {
  describe('lerEstadoTriagem', () => {
    it('lê aba, página (a partir de 1 na URL), busca e categoria', () => {
      expect(lerEstadoTriagem({ aba: 'excecoes', pagina: '3', busca: 'joao', categoria: '7' })).toEqual({
        aba: 'EXCECOES',
        pagina: 2,
        busca: 'joao',
        categoria: 7,
      });
      expect(lerEstadoTriagem({ aba: 'historico' }).aba).toBe('HISTORICO');
      expect(lerEstadoTriagem({ aba: 'regular' }).aba).toBe('REGULAR');
    });

    it('sem parâmetros, usa o estado inicial', () => {
      expect(lerEstadoTriagem({})).toEqual(ESTADO_INICIAL_TRIAGEM);
    });

    it('aba desconhecida ou repetida volta para a regular', () => {
      expect(lerEstadoTriagem({ aba: 'EXCECOES' }).aba).toBe('REGULAR');
      expect(lerEstadoTriagem({ aba: 'outra' }).aba).toBe('REGULAR');
      expect(lerEstadoTriagem({ aba: ['excecoes', 'historico'] }).aba).toBe('REGULAR');
    });

    for (const pagina of ['abc', '0', '-1', '2.5', '1e3', '', ' 2', '2147483648']) {
      it(`página inválida "${pagina}" volta para a primeira`, () => {
        expect(lerEstadoTriagem({ pagina }).pagina).toBe(0);
      });
    }

    it('aceita página com zeros à esquerda e até o limite do Pageable', () => {
      expect(lerEstadoTriagem({ pagina: '02' }).pagina).toBe(1);
      expect(lerEstadoTriagem({ pagina: '2147483647' }).pagina).toBe(2147483646);
    });

    for (const categoria of ['abc', '0', '-3', '1.5', '']) {
      it(`categoria inválida "${categoria}" fica sem filtro`, () => {
        expect(lerEstadoTriagem({ categoria }).categoria).toBeUndefined();
      });
    }

    it('tira os espaços das pontas da busca e limita o tamanho', () => {
      expect(lerEstadoTriagem({ busca: '  maria  ' }).busca).toBe('maria');
      expect(lerEstadoTriagem({ busca: '   ' }).busca).toBe('');
      expect(lerEstadoTriagem({ busca: 'a'.repeat(TAMANHO_MAXIMO_BUSCA + 20) }).busca.length).toBe(TAMANHO_MAXIMO_BUSCA);
    });
  });

  describe('parametrosDoEstadoTriagem', () => {
    it('omite os valores padrão', () => {
      expect(parametrosDoEstadoTriagem(ESTADO_INICIAL_TRIAGEM)).toEqual({});
    });

    it('grava a página a partir de 1 e a aba em minúsculas', () => {
      expect(parametrosDoEstadoTriagem({ aba: 'HISTORICO', pagina: 1, busca: 'ana', categoria: 4 })).toEqual({
        aba: 'historico',
        pagina: '2',
        busca: 'ana',
        categoria: '4',
      });
    });
  });

  describe('parametrosDaFila', () => {
    it('repassa só os quatro parâmetros da triagem, já validados', () => {
      expect(parametrosDaFila({ aba: 'excecoes', pagina: '2', busca: ' ana ', categoria: '3', outro: 'x', id: '9' })).toEqual({
        aba: 'excecoes',
        pagina: '2',
        busca: 'ana',
        categoria: '3',
      });
    });

    it('descarta valores inválidos e padrão', () => {
      expect(parametrosDaFila({ aba: 'regular', pagina: '0', categoria: 'abc' })).toEqual({});
    });
  });

  describe('mesmosParametros', () => {
    it('compara chaves e valores, sem depender da ordem', () => {
      expect(mesmosParametros({ aba: 'excecoes', pagina: '2' }, { pagina: '2', aba: 'excecoes' })).toBeTrue();
      expect(mesmosParametros({}, {})).toBeTrue();
      expect(mesmosParametros({ aba: 'excecoes' }, { aba: 'historico' })).toBeFalse();
      expect(mesmosParametros({ aba: 'excecoes' }, {})).toBeFalse();
      expect(mesmosParametros({ aba: ['excecoes', 'historico'] }, { aba: 'excecoes' })).toBeFalse();
    });
  });
});
