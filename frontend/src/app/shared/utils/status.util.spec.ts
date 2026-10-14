import { MotivoRevisao, StatusProtocolo } from '../../core/models/enums';
import {
  mensagemRevisaoAluno,
  statusAlunoBadgeClass,
  statusAlunoLabel,
  statusBadgeClass,
  statusLabel,
} from './status.util';

const STATUS_EM_ANALISE = [
  StatusProtocolo.ENVIADO,
  StatusProtocolo.PROCESSANDO_OCR,
  StatusProtocolo.AGUARDANDO_AUDITORIA,
  StatusProtocolo.REVISAO_NECESSARIA,
];

describe('status.util', () => {
  describe('visão do aluno', () => {
    it('mostra "Em análise" com o mesmo badge para todo status não decidido', () => {
      for (const status of STATUS_EM_ANALISE) {
        expect(statusAlunoLabel(status)).toBe('Em análise');
        expect(statusAlunoBadgeClass(status)).toBe('bg-amber-100 text-amber-700');
      }
    });

    it('mantém rótulo e badge de aprovado e rejeitado', () => {
      expect(statusAlunoLabel(StatusProtocolo.APROVADO)).toBe('Aprovado');
      expect(statusAlunoLabel(StatusProtocolo.REJEITADO)).toBe('Rejeitado');
      expect(statusAlunoBadgeClass(StatusProtocolo.APROVADO)).toBe(statusBadgeClass(StatusProtocolo.APROVADO));
      expect(statusAlunoBadgeClass(StatusProtocolo.REJEITADO)).toBe(statusBadgeClass(StatusProtocolo.REJEITADO));
    });

    it('mostra a mensagem amigável só para divergência de nome em análise', () => {
      expect(mensagemRevisaoAluno(StatusProtocolo.REVISAO_NECESSARIA, MotivoRevisao.DIVERGENCIA_DADOS_ALUNO)).toBe(
        'O nome no certificado não confere com o seu cadastro.',
      );
      for (const motivo of [
        MotivoRevisao.BAIXA_CONFIANCA_OCR,
        MotivoRevisao.CARGA_HORARIA_NAO_IDENTIFICADA,
        MotivoRevisao.TEXTRACT_INDISPONIVEL,
        null,
      ]) {
        expect(mensagemRevisaoAluno(StatusProtocolo.REVISAO_NECESSARIA, motivo)).toBeNull();
      }
    });

    it('oculta a mensagem de divergência depois da decisão', () => {
      expect(mensagemRevisaoAluno(StatusProtocolo.APROVADO, MotivoRevisao.DIVERGENCIA_DADOS_ALUNO)).toBeNull();
      expect(mensagemRevisaoAluno(StatusProtocolo.REJEITADO, MotivoRevisao.DIVERGENCIA_DADOS_ALUNO)).toBeNull();
    });
  });

  it('mantém os rótulos detalhados da coordenação', () => {
    expect(statusLabel(StatusProtocolo.AGUARDANDO_AUDITORIA)).toBe('Aguardando Auditoria');
    expect(statusLabel(StatusProtocolo.REVISAO_NECESSARIA)).toBe('Revisão Necessária');
    expect(statusBadgeClass(StatusProtocolo.REVISAO_NECESSARIA)).toBe('bg-orange-100 text-orange-700');
  });
});
