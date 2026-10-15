import { EixoAcademico } from '../../core/models/enums';

const EIXO_LABELS: Record<EixoAcademico, string> = {
  [EixoAcademico.ENSINO]: 'Ensino',
  [EixoAcademico.PESQUISA]: 'Pesquisa',
  [EixoAcademico.EXTENSAO]: 'Extensão',
};

export const EIXOS_ORDENADOS: readonly EixoAcademico[] = [EixoAcademico.ENSINO, EixoAcademico.PESQUISA, EixoAcademico.EXTENSAO];

export function eixoLabel(eixo: EixoAcademico): string {
  return EIXO_LABELS[eixo] ?? eixo;
}
