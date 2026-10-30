import {
  AcaoAuditoria,
  EixoAcademico,
  FaixaProgresso,
  ModoCalculoCategoria,
  MotivoRevisao,
  Role,
  SituacaoAluno,
  StatusPreliminarSugestao,
  StatusProtocolo,
  TipoNotificacao,
} from './enums';

// Requests

export interface LoginRequest {
  email: string;
  senha: string;
}

export interface AlterarSenhaRequest {
  senhaAtual: string;
  novaSenha: string;
}

export interface UploadCertificadoRequest {
  categoriaId: number;
}

export interface DecisaoAuditoriaRequest {
  acao: AcaoAuditoria;
  categoriaId: number | null;
  cargaHorariaDeclarada: number | null;
  justificativa: string | null;
}

export interface SimulacaoRecalculoRequest {
  categoriaId: number;
  cargaHorariaDeclarada: number;
}

export interface CategoriaRequest {
  nome: string;
  tetoHoras: number | null;
  eixoAcademico: EixoAcademico;
  modoCalculo: ModoCalculoCategoria;
  percentualAproveitamento: number | null;
  horasFixasPorComprovante: number | null;
  horasMinimasComprovante: number | null;
  horasMaximasComprovante: number | null;
}

export interface AtivarCategoriaRequest {
  ativa: boolean;
}

export interface CursoRequest {
  nome: string;
  cargaHorariaComplementarExigida: number;
}

// Responses

export interface TokenResponse {
  accessToken: string;
  tokenType: string;
  expiresInMs: number;
  trocaSenhaObrigatoria: boolean;
}

export interface UsuarioResponse {
  id: number;
  nome: string;
  email: string;
  role: Role;
  matricula: string | null;
}

export interface CursoResponse {
  id: number;
  nome: string;
  cargaHorariaComplementarExigida: number;
}

export interface CategoriaResponse {
  id: number;
  nome: string;
  tetoHoras: number | null;
  eixoAcademico: EixoAcademico;
  modoCalculo: ModoCalculoCategoria;
  percentualAproveitamento: number | null;
  horasFixasPorComprovante: number | null;
  horasMinimasComprovante: number | null;
  horasMaximasComprovante: number | null;
  ativa: boolean;
}

export interface ProtocoloResponse {
  id: number;
  categoriaNome: string;
  status: StatusProtocolo;
  motivoRevisao: MotivoRevisao | null;
  cargaHorariaDeclarada: number | null;
  cargaHorariaAproveitada: number | null;
  justificativaDecisao: string | null;
  dataEnvio: string;
  dataAtualizacao: string;
}

export interface TriagemItemResponse {
  protocoloId: number;
  alunoNome: string;
  alunoMatricula: string | null;
  categoriaNome: string;
  status: StatusProtocolo;
  motivoRevisao: MotivoRevisao | null;
  cargaHorariaDeclarada: number | null;
  cargaHorariaAproveitada: number | null;
  dataEnvio: string;
  dataAtualizacao: string;
  justificativaDecisao: string | null;
  avaliadoPorNome: string | null;
}

export interface HorasPorEixoResponse {
  eixo: EixoAcademico;
  horasAproveitadas: number;
}

export interface CategoriaProgressoResponse {
  categoriaId: number;
  nome: string;
  eixo: EixoAcademico;
  tetoHoras: number | null;
  horasAproveitadas: number;
  horasRestantes: number | null;
  limiteAtingido: boolean;
  limiteComprovantes: number | null;
  emAnalise: number;
  ativa: boolean;
}

export interface DashboardAlunoResponse {
  cargaHorariaComplementarExigida: number;
  totalHorasAproveitadas: number;
  percentualConcluido: number;
  situacao: SituacaoAluno;
  horasPorEixo: HorasPorEixoResponse[];
  categorias: CategoriaProgressoResponse[];
}

export interface AlunosPorFaixaResponse {
  faixa: FaixaProgresso;
  quantidade: number;
}

export interface CategoriaMaisUsadaResponse {
  categoriaId: number;
  nome: string;
  ativa: boolean;
  horasAprovadas: number;
}

export interface EnviosPorMesResponse {
  ano: number;
  mes: number;
  quantidade: number;
}

export interface RevisoesPorMotivoResponse {
  motivo: MotivoRevisao;
  quantidade: number;
}

export interface DashboardCoordenadorResponse {
  totalPendentes: number;
  totalEmAnalise: number;
  totalAprovados: number;
  totalRejeitados: number;
  totalAlunosAptos: number;
  totalAlunosPendentes: number;
  alunosPorFaixa: AlunosPorFaixaResponse[];
  categoriasMaisUsadas: CategoriaMaisUsadaResponse[];
  enviosPorMes: EnviosPorMesResponse[];
  totalDiretoAuditoria: number;
  revisoesPorMotivo: RevisoesPorMotivoResponse[];
}

export interface SugestaoAproveitamentoResponse {
  horasAproveitaveisSugeridas: number;
  statusPreliminar: StatusPreliminarSugestao;
  saldoRestanteCategoria: number | null;
  saldoRestanteCurso: number;
}

export interface SplitScreenResponse {
  protocoloId: number;
  presignedUrl: string;
  alunoNome: string;
  alunoId: number;
  categoriaId: number;
  categoriaNome: string;
  status: StatusProtocolo;
  motivoRevisao: MotivoRevisao | null;
  nomeAlunoDetectado: string | null;
  confiancaNome: number | null;
  cargaHorariaDetectada: number | null;
  confiancaCargaHoraria: number | null;
  dataEvento: string | null;
  confiancaDataEvento: number | null;
  confiancaOcr: number | null;
  cargaHorariaAproveitada: number | null;
  dataAtualizacao: string;
  justificativaDecisao: string | null;
  avaliadoPorNome: string | null;
}

export interface DocumentoResponse {
  presignedUrl: string;
}

export interface NotificacaoResponse {
  id: number;
  protocoloId: number;
  tipo: TipoNotificacao;
  titulo: string;
  mensagem: string;
  lida: boolean;
  dataCriacao: string;
}

export interface ContagemNotificacoesResponse {
  naoLidas: number;
}

export interface MarcacaoNotificacoesResponse {
  atualizadas: number;
}

export interface CadastrarAlunoRequest {
  nome: string;
  email: string;
  matricula: string;
  cursoId: number;
}

export interface AlunoCadastradoResponse {
  id: number;
  nome: string;
  email: string;
  matricula: string;
  cursoId: number;
  cursoNome: string;
  senhaProvisoria: string;
}

export interface SenhaRedefinidaResponse {
  id: number;
  nome: string;
  email: string;
  matricula: string;
  senhaProvisoria: string;
}

export interface AlunoResumoResponse {
  id: number;
  nome: string;
  matricula: string | null;
  cursoNome: string | null;
  cargaHorariaExigida: number | null;
  horasAprovadas: number;
  situacao: SituacaoAluno;
  ativo: boolean;
}

export interface StatusContaResponse {
  id: number;
  nome: string;
  email: string;
  matricula: string | null;
  ativo: boolean;
}
