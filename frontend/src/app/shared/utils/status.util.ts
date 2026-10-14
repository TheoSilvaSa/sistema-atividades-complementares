import { MotivoRevisao, StatusPreliminarSugestao, StatusProtocolo } from '../../core/models/enums';

const STATUS_LABELS: Record<StatusProtocolo, string> = {
  [StatusProtocolo.ENVIADO]: 'Enviado',
  [StatusProtocolo.PROCESSANDO_OCR]: 'Processando OCR',
  [StatusProtocolo.AGUARDANDO_AUDITORIA]: 'Aguardando Auditoria',
  [StatusProtocolo.REVISAO_NECESSARIA]: 'Revisão Necessária',
  [StatusProtocolo.APROVADO]: 'Aprovado',
  [StatusProtocolo.REJEITADO]: 'Rejeitado',
};

const STATUS_BADGE_CLASSES: Record<StatusProtocolo, string> = {
  [StatusProtocolo.ENVIADO]: 'bg-slate-100 text-slate-700',
  [StatusProtocolo.PROCESSANDO_OCR]: 'bg-slate-100 text-slate-700',
  [StatusProtocolo.AGUARDANDO_AUDITORIA]: 'bg-amber-100 text-amber-700',
  [StatusProtocolo.REVISAO_NECESSARIA]: 'bg-orange-100 text-orange-700',
  [StatusProtocolo.APROVADO]: 'bg-emerald-100 text-emerald-700',
  [StatusProtocolo.REJEITADO]: 'bg-red-100 text-red-700',
};

const MOTIVO_REVISAO_LABELS: Record<MotivoRevisao, string> = {
  [MotivoRevisao.BAIXA_CONFIANCA_OCR]: 'Baixa confiança do OCR',
  [MotivoRevisao.CARGA_HORARIA_NAO_IDENTIFICADA]: 'Carga horária não identificada',
  [MotivoRevisao.DIVERGENCIA_DADOS_ALUNO]: 'Divergência nos dados do aluno',
  [MotivoRevisao.TEXTRACT_INDISPONIVEL]: 'Serviço de OCR indisponível',
};

const STATUS_PRELIMINAR_LABELS: Record<StatusPreliminarSugestao, string> = {
  [StatusPreliminarSugestao.SUGERIDO_APROVADO]: 'Sugerido Aprovado',
  [StatusPreliminarSugestao.ABAIXO_DO_MINIMO_EXIGIDO]: 'Atenção: Carga Horária Abaixo do Mínimo Exigido',
  [StatusPreliminarSugestao.TETO_CATEGORIA_EXCEDIDO]: 'Atenção: Teto da Categoria Excedido',
  [StatusPreliminarSugestao.CARGA_CURRICULAR_ATINGIDA]: 'Carga Horária Curricular Atingida',
};

export function statusLabel(status: StatusProtocolo): string {
  return STATUS_LABELS[status] ?? status;
}

export function statusBadgeClass(status: StatusProtocolo): string {
  return STATUS_BADGE_CLASSES[status] ?? 'bg-slate-100 text-slate-700';
}

export function motivoRevisaoLabel(motivo: MotivoRevisao | null): string | null {
  return motivo ? (MOTIVO_REVISAO_LABELS[motivo] ?? motivo) : null;
}

export function statusPreliminarLabel(status: StatusPreliminarSugestao): string {
  return STATUS_PRELIMINAR_LABELS[status] ?? status;
}

const STATUS_FINAIS: readonly StatusProtocolo[] = [StatusProtocolo.APROVADO, StatusProtocolo.REJEITADO];

function emAnalise(status: StatusProtocolo): boolean {
  return !STATUS_FINAIS.includes(status);
}

export function statusAlunoLabel(status: StatusProtocolo): string {
  return emAnalise(status) ? 'Em análise' : statusLabel(status);
}

export function statusAlunoBadgeClass(status: StatusProtocolo): string {
  return emAnalise(status) ? 'bg-amber-100 text-amber-700' : statusBadgeClass(status);
}

export function mensagemRevisaoAluno(status: StatusProtocolo, motivo: MotivoRevisao | null): string | null {
  return emAnalise(status) && motivo === MotivoRevisao.DIVERGENCIA_DADOS_ALUNO
    ? 'O nome no certificado não confere com o seu cadastro.'
    : null;
}
