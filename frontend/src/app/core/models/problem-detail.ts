/** Código do 403 de quem ainda precisa trocar a senha provisória. */
export const CODIGO_TROCA_SENHA_OBRIGATORIA = 'TROCA_SENHA_OBRIGATORIA';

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
