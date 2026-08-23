\# Contexto e Especificação do Projeto: Sistema de Gestão e Validação de Atividades Complementares com IA (TCC)





\## Stack Tecnológica \& Infraestrutura



\- \*\*Back-end:\*\* Java 21 com Spring Boot 3+ (Spring Data JPA, Spring Security, Maven, Lombok).



\- \*\*Front-end:\*\* Angular com TypeScript e Tailwind CSS / Bootstrap.



\- \*\*Banco de Dados:\*\* PostgreSQL (Mapeamento ORM via JPA/Hibernate com entidades fortemente tipadas. \*Sem colunas de JSON bruto\*).



\- \*\*Storage de Arquivos \& Padrão S3 (RNF11):\*\* Amazon S3.

&#x20; - \*Regra de Armazenamento:\* Os arquivos físicos (PDF, PNG, JPEG) ficam exclusivamente no bucket S3. O PostgreSQL armazena apenas o caminho relativo (`path`), o hash SHA-256 de integridade e os metadados.

&#x20; - \*Estrutura de Prefixos (Pastas):\*

&#x20;   - `a-processar/`: Upload temporário e pré-processamento antes do envio para o Textract.

&#x20;   - `processados/`: Armazenamento definitivo pós-OCR. O path no PostgreSQL deve seguir o padrão `processados/{ano}/{aluno\_id}/{protocolo\_id}\_{hash\_sha256}.{ext}`.

&#x20;   - `resultados/`: Armazenamento de relatórios consolidados gerados em PDF/CSV.

&#x20; - \*Segurança \& Acesso (LGPD):\* Bucket com bloqueio público total ativado (`Block all public access = ON`) e criptografia padrão `SSE-S3`. A visualização de documentos no front-end (\*Split Screen\* e histórico) deve ser feita exclusivamente via \*\*Presigned URLs\*\* temporárias geradas pelo Spring Boot.



\- \*\*Visão Computacional / OCR (RF04, RNF03, RNF04):\*\* Amazon Textract (`software.amazon.awssdk:textract` v2 em Java) via HTTPS REST/JSON.

&#x20; - \*Metadados extraídos:\* Nome da Instituição Emissora, Data do Evento e Carga Horária Declarada (precisão >= 80%).



\- \*\*Autenticação \& Segurança (RF01, RNF06):\*\* JWT + Spring Security com RBAC (`ROLE\_ALUNO` e `ROLE\_COORDENADOR`). Senhas criptografadas com \*\*BCrypt\*\* e conformidade com a LGPD.





\---





\## Regras de Negócio, Algoritmos e Arquitetura Central





\### 1. Máquina de Estados dos Protocolos (RF06)



Ciclo de vida dos certificados/protocolos no banco PostgreSQL e no Spring Boot:



`ENVIADO` -> `PROCESSANDO\_OCR` -> `AGUARDANDO\_AUDITORIA` / `REVISAO\_NECESSARIA` -> `APROVADO` / `REJEITADO`





\- \*\*Gatilhos para Fila de Exceções (`REVISAO\_NECESSARIA`):\*\*

&#x20; 1. Baixa confiança nas respostas/queries do OCR.

&#x20; 2. Ausência/não identificação da carga horária no documento.

&#x20; 3. Divergência nos dados do aluno.

&#x20; 4. Timeout de 10s ou indisponibilidade na API do Amazon Textract (RNF09 - Fallback).





\### 2. Motor de Regras de Negócio (RF05, RF08, RF11, RNF07)



A lógica deve ser isolada em classes de serviço dedicadas (`@Service`) aplicando o padrão \*\*Strategy\*\* (RNF07), separada dos controllers HTTP:



1\. Identificar a categoria da atividade no regulamento.

2\. Calcular o percentual de aproveitamento (`Carga Horária Lida \* % Aproveitamento`).

3\. Verificar se o resultado ultrapassa o teto máximo permitido para a categoria.

4\. Somar o valor ao histórico prévio do aluno e confrontar com a \*\*Carga Horária Total Curricular do Curso\*\* (paramétrica, ex: 200h).

5\. Retornar a sugestão de "Horas a Aproveitar" e o status preliminar ("Sugerido Aprovado" ou "Atenção: Teto Excedido").





\---





\## Fluxos e Funcionalidades por Perfil





\### 1. Visão / Perfil do Aluno (`ROLE\_ALUNO`)



\- \*\*Autenticação (RF01):\*\* Login com seleção de perfil "Aluno", credenciais validadas via JWT.



\- \*\*Submissão de Certificados (RF02, RF03, RNF08):\*\*

&#x20; - Validação de upload: rejeição de arquivos > 5MB e formatos que não sejam `.pdf`, `.png` ou `.jpeg`.

&#x20; - Tratamento prévio da imagem no Java (escala de cinza e remoção de ruídos).

&#x20; - Upload para o Amazon S3 e criação do registro sob status `ENVIADO` -> `PROCESSANDO\_OCR`.



\- \*\*Acompanhamento e Histórico (RF09, RF14):\*\*

&#x20; - Lista cronológica dos certificados com status em tempo real e parecer descritivo em caso de indeferimento.

&#x20; - Notificações de mudança de status.



\- \*\*Dashboard Analítico (RF09):\*\*

&#x20; - Barra de progresso visual de horas validadas frente à carga horária total exigida pelo curso.

&#x20; - Gráficos de distribuição de horas por categoria/eixo.





\### 2. Visão / Perfil da Coordenação (`ROLE\_COORDENADOR`)



\- \*\*Autenticação (RF01):\*\* Login administrativo com privilégios de alto nível.



\- \*\*Fila de Triagem e Exceções (RF10):\*\*

&#x20; - Cards métricos superiores (Pendentes, Em Análise, Aprovados, Rejeitados).

&#x20; - Tabela ordenada por data com separação de fluxo regular (`AGUARDANDO\_AUDITORIA`) e exceções (`REVISAO\_NECESSARIA`).



\- \*\*Auditoria Assistida Lado a Lado / Human-in-the-Loop (RF07, RF08):\*\*

&#x20; - \*Split Screen\*: Documento original do S3 (via Presigned URL) à esquerda + formulário com inferências da IA à direita.

&#x20; - Recálculo dinâmico em tempo real caso a coordenação altere categoria ou carga horária.

&#x20; - Ações de decisão: `Aprovar`, `Rejeitar` (com preenchimento obrigatório de justificativa) e `Cancelar`.



\- \*\*Configuração de Regras (RF11):\*\*

&#x20; - Definição da Carga Horária Total Curricular do Curso.

&#x20; - CRUD de categorias (nome, teto de horas, % de aproveitamento e toggle `ativa = boolean` para Soft Delete).



\- \*\*Dashboard e Relatórios Gerenciais (RF13):\*\*

&#x20; - Métricas globais da turma (alunos aptos a colar grau vs. pendentes).

&#x20; - Exportação de relatórios consolidados em formatos \*\*CSV e PDF\*\*.





\---





\## Trilha de Auditoria (RF12)



\- \*\*Logs Inalteráveis:\*\* Gravação em tabela relacional a cada decisão de protocolo: `id\_log`, `id\_usuario`, `id\_protocolo`, `acao\_realizada`, `justificativa`, `ip\_origem` e `timestamp`.





\---





\## Restrições Técnicas \& Diretrizes de Implementação





\### Back-end (Spring Boot 3 / Java 21)



\- \*\*Estrutura em Camadas:\*\* Siga estritamente `controller` -> `service` -> `repository` -> `domain/entity`.



\- \*\*Validação:\*\* Utilize `@Valid` e Bean Validation (`jakarta.validation.\*`) em todos os DTOs de entrada.



\- \*\*DTOs vs. Entidades:\*\* Nunca exponha entidades JPA diretamente nos Controllers; utilize Java Records como DTOs.



\- \*\*Tratamento de Exceções:\*\* Centralize o tratamento de erros em um `@RestControllerAdvice` retornando o padrão RFC 7807 (`ProblemDetail`).



\- \*\*Idempotência \& S3:\*\* 

&#x20; - Gerar o hash SHA-256 do arquivo antes do upload para verificar duplicações no banco de dados e evitar execuções redundantes no Textract.

&#x20; - O serviço S3 deve implementar a geração de Presigned URLs com tempo de expiração curto para visualização segura no front-end.





\### Front-end (Angular)



\- \*\*Padrão de Componentes:\*\* Utilize standalone components e arquitetura baseada em Signals/RxJS.



\- \*\*Contratos:\*\* Espelhe as interfaces TypeScript exatamente de acordo com os DTOs do Spring Boot.





\### Protocolo de Trabalho



1\. Não altere a assinatura de métodos ou contratos de API existentes sem confirmação prévia.



2\. Ao criar novos endpoints ou regras de cálculo, inclua testes unitários correspondentes.



3\. Mantenha o código limpo, sem comentários desnecessários ou código morto.

