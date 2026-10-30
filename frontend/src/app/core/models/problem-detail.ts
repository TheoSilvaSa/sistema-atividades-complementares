/** Código do 403 de quem ainda precisa trocar a senha provisória. */
export const CODIGO_TROCA_SENHA_OBRIGATORIA = 'TROCA_SENHA_OBRIGATORIA';

/** Código do 401 de conta inativa, no login (só com a senha correta) e em qualquer requisição de sessão aberta. */
export const CODIGO_CONTA_INATIVA = 'CONTA_INATIVA';

/** Código do 401 de um token emitido antes de uma troca ou redefinição de senha. */
export const CODIGO_SESSAO_EXPIRADA = 'SESSAO_EXPIRADA';

export interface ProblemDetail {
  type?: string;
  title?: string;
  status: number;
  detail?: string;
  instance?: string;
  timestamp?: string;
  errors?: Record<string, string>;
  codigo?: string;
}
