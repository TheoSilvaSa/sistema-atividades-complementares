-- Etapa 5A da gestão de contas: invalidação das sessões emitidas antes de uma troca ou redefinição de senha.
-- Tokens com iat anterior a este instante (truncado para segundos) são recusados. NULL para todos os usuários
-- existentes, para nenhum ser deslogado pela migração. TIMESTAMPTZ guarda o instante absoluto, sem depender do
-- fuso da JVM nem da sessão do banco.
ALTER TABLE usuario ADD COLUMN sessoes_invalidadas_em TIMESTAMP WITH TIME ZONE;
