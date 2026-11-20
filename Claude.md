# Sistema de Gestão e Validação de Atividades Complementares com IA (TCC)

Plataforma web que automatiza a leitura, a triagem e a pré-validação de certificados de atividades complementares. O aluno envia o certificado, um pipeline de IA (Amazon Textract + Google Gemini) extrai os dados e a coordenação decide pela aprovação ou rejeição em uma tela de auditoria lado a lado (Human-in-the-Loop), apoiada por um motor de regras parametrizável.

Este arquivo descreve **o sistema como ele está implementado**. Em caso de divergência com documentos antigos (monografia, projeto de software da Fábrica I), vale o que está aqui e no código.

---

## Stack e infraestrutura

- **Back-end:** Java 21, Spring Boot 3.5 (Web, Data JPA, Security, Validation), Maven, Lombok, JWT (jjwt 0.12), OpenPDF 2.4 (extrato) e PDFBox 3 (conversão de PDF e leitura nos testes).
- **Front-end:** Angular 17 com TypeScript, standalone components, Signals/RxJS, Tailwind CSS e Chart.js 4.5 (só no painel da coordenação).
- **Banco:** PostgreSQL 16. Esquema versionado **exclusivamente** pelo Flyway (`backend/src/main/resources/db/migration`, V1 a V12). `ddl-auto: validate`: nunca alterar o esquema por fora de uma nova migração.
- **Desenvolvimento local:** `docker-compose.yml` sobe apenas o PostgreSQL, com o banco de desenvolvimento e o de testes (ver Testes). Back-end na porta 8080 (perfil `dev`), front-end em `http://localhost:4200`.
- **Perfis Spring:** `dev`, `prod` e `test`. Credenciais sempre por variável de ambiente (`DB_*`, `JWT_SECRET`, `AWS_REGION`, `S3_BUCKET_NAME`, `GEMINI_API_KEY`, `GEMINI_MODEL`, `GEMINI_FALLBACK_MODEL`, `GEMINI_CONNECT_TIMEOUT_MS`, `GEMINI_READ_TIMEOUT_MS`, `GEMINI_TOTAL_TIMEOUT_MS`, `GEMINI_MAX_ATTEMPTS`, `GEMINI_BACKOFF_INITIAL_MS`, `GEMINI_MIN_ATTEMPT_MS`, `TEXTRACT_TIMEOUT_MS`, `TEXTRACT_MIN_CONFIDENCE`, `CORS_ALLOWED_ORIGINS`).
- **`JWT_SECRET` é obrigatória fora do `dev`** (mínimo de 32 caracteres): o `application.yml` não tem valor padrão e a aplicação não sobe sem ela. Só o `application-dev.yml` traz uma chave fixa de desenvolvimento, sobrescrevível pela variável; o perfil `test` usa a chave do `src/test/resources/application-test.yml`.
- **Produção:** ainda não publicada. Não há Dockerfile nem Nginx no repositório.

### Log da aplicação
- Só propriedades do Spring Boot (Logback padrão), sem `logback-spring.xml`.
- **Perfil `dev`:** console (como antes) e também arquivo `logs/atividades-complementares.log`, relativo ao diretório de trabalho (pelo IntelliJ e pelo `./mvnw spring-boot:run` em `backend/`, cai em `backend/logs/`). O caminho pode ser sobrescrito pela variável `LOGGING_FILE_NAME`. Rotação: novo arquivo `.gz` a cada 10 MB e a cada dia, guardando 14 dias, com limite total de 200 MB.
- Níveis no `dev`: `br.edu.tcc.atividades`, `TextractService` e `GeminiExtractionService` em `DEBUG` (resposta bruta do Gemini e detalhe das falhas); `org.hibernate.SQL` em `INFO`. Para depurar consultas, trocar para `DEBUG` (o comentário no `application-dev.yml` explica). Não religar `spring.jpa.show-sql`: ele escreve no `System.out`, fora do arquivo, e duplica o SQL.
- **Perfis `prod` e base:** só console e só `INFO`. O DEBUG da extração por IA fica restrito ao `dev`. Em produção, a saída padrão deve ser coletada pela plataforma do deploy, sem arquivo.
- **Perfil `test`:** `logging.file.name` vazio no `application-test.yml`, então a suíte não grava arquivo (só o console, lido pelos testes com `OutputCaptureExtension`). Os `*LiveTest` não sobem o contexto Spring e usam o Logback padrão, só no console.
- `.gitignore` ignora `logs/` e `backend/logs/` (o `*.log` não cobria os `.gz` rotacionados).
- **Dados pessoais no log:** o nome do aluno extraído aparece no resumo da extração (INFO) e na resposta bruta do Gemini (DEBUG); no `dev`, fica no arquivo por até 14 dias. Senhas, hashes, senha provisória, tokens, chaves e o texto completo do certificado não são logados. Exceção rara: o `log.error` do 500 genérico grava a exceção inteira, e uma violação de banco não tratada pode trazer o `DETAIL` do PostgreSQL com valores da linha.
- **Pendências conhecidas (fora do escopo por ora):**
  - a chave do Gemini vai na query string (`?key=`) da URL do `generateContent`; mensagens de exceção de I/O com a URL poderiam expô-la no log. A correção prevista é enviá-la no header `x-goog-api-key`;
  - `LoginRequest`, `AlterarSenhaRequest` e `TokenResponse` usam o `toString` padrão do record, que mostra a senha ou o token. Nenhum log os imprime hoje; a correção prevista é mascarar o `toString`, como em `AlunoCadastradoResponse` e `SenhaRedefinidaResponse`.

### Armazenamento (Amazon S3, RNF11)
- Arquivos físicos ficam **somente** no S3. O PostgreSQL guarda o `path` do objeto, o `hash_sha256` e os metadados.
- Prefixos:
  - `a-processar/`: arquivo recém-enviado, antes da decisão da coordenação;
  - `processados/{ano}/{aluno_id}/{protocolo_id}_{hash}.{ext}`: destino após aprovar ou rejeitar, gravado só depois do commit da decisão (ver Decisão e auditoria). O ano vem do `Clock`, no fuso `America/Sao_Paulo`.
- Bucket privado (Block Public Access) com SSE-S3. O front-end acessa arquivos **apenas** por Presigned URL (expiração padrão de 300 s).
- O hash SHA-256 é calculado antes do upload; `uk_documento_hash_sha256` impede reenvio do mesmo arquivo (HTTP 409).

### Pipeline de extração (RF03, RF04, RNF09)
Fluxo **síncrono**, dentro da própria requisição de envio (`CertificadoService.submeter`):
1. `ImagemPreProcessamentoService`: escala de cinza + box blur 3x3, **apenas para PNG/JPEG**.
2. Upload do original para `a-processar/`.
3. `TextractService.analisarDocumento` (**Façade**): se for PDF, `PdfConversaoService` renderiza **só a 1ª página** em PNG a 200 DPI (o Textract síncrono não aceita PDF multipágina). Em seguida chama `DetectDocumentText` e junta os blocos `LINE` em texto bruto.
4. `GeminiExtractionService.extrairCampos` (**Adapter**): envia o texto ao Gemini (`generateContent`, resposta JSON validada por `RESPONSE_SCHEMA`) e converte para o record `TextractExtractionResult`.
5. Campos extraídos: **nome do aluno, data do evento e carga horária**, cada um com seu grau de confiança, mais a confiança geral. **Não** se extrai mais o nome da instituição emissora (coluna removida na V4). A carga vem do Gemini como número decimal (`NUMBER` no schema, para ele não arredondar) e é truncada para baixo no `GeminiExtractionService` (113,5 → 113); valor fora da faixa de `Integer` vira nulo.
6. `avaliarGatilhos`, nesta ordem:
   - confiança geral < `TEXTRACT_MIN_CONFIDENCE` (80) → `BAIXA_CONFIANCA_OCR`;
   - carga horária nula → `CARGA_HORARIA_NAO_IDENTIFICADA`;
   - nome extraído que não confere com o cadastro → `DIVERGENCIA_DADOS_ALUNO`. Princípio: na dúvida, divergência (só leva à revisão manual, nunca rejeita). Regra em `divergeDosDadosDoAluno`:
     - normalização dos dois nomes: sem acentos, em maiúsculas, apóstrofo removido (D'Ávila → DAVILA), qualquer outro caractere que não seja letra vira separador (pontos, vírgulas, hífens), conectivos (`DA`, `DE`, `DO`, `DAS`, `DOS`, `E`) descartados e títulos no início (`TITULOS_NOME`: Sr., Sra., Dr., Dra., Prof., Profa., Professor(a), Eng., Enga.) ignorados. Os tokens ficam em ordem;
     - nome extraído nulo ou sem tokens → sem divergência;
     - o primeiro nome do extraído tem de ser igual ao do cadastro (uma inicial, como "G. Silva", não confere);
     - sobrenomes identificadores = demais tokens com 2 letras ou mais e fora de `SUFIXOS_NOME` (Filho, Filha, Júnior, Jr, Neto, Neta, Sobrinho, Sobrinha). Pelo menos um do extraído tem de estar entre os do cadastro. Extraído só com o primeiro nome (ou com iniciais e sufixos) → divergência; cadastro sem sobrenome identificador → basta o primeiro nome;
     - viram divergência, de propósito: "Theo Silva" × "Gabriel Cândido Ribeiro da Silva", apelidos, ordem invertida ("SILVA, Gabriel"), o segundo prenome no lugar do primeiro ("Pedro Alves" × "João Pedro Alves") e erros de grafia do OCR. Risco conhecido: a regra não distingue prenome de sobrenome, então "Ana Maria" passa contra "Ana Maria Souza".
7. Falha do Textract (`SdkException`/timeout de 10 s), Gemini indisponível (ver abaixo), resposta inválida do Gemini ou chave do Gemini ausente → `TextractExtractionResult.indisponivel()` → `TEXTRACT_INDISPONIVEL`. A aplicação **nunca** deve falhar o envio por indisponibilidade da IA.
8. Categoria de `HORAS_FIXAS` cujo único problema foi carga ausente: assume `horasFixasPorComprovante` e não vai para revisão.

#### Resiliência da chamada ao Gemini (RNF09)
- O `geminiRestClient` usa o cliente HTTP do JDK (`JdkClientHttpRequestFactory`) com timeout de conexão (`GEMINI_CONNECT_TIMEOUT_MS`, 5 s) e de leitura (`GEMINI_READ_TIMEOUT_MS`, 20 s). Não usar o Apache HttpClient 5 (vem do AWS SDK): ele não tinha timeout de leitura útil e repetia 429/503 sozinho, por fora do nosso controle.
- **Orçamento total** (`GEMINI_TOTAL_TIMEOUT_MS`, 30 s) somando todas as tentativas e esperas. Cada tentativa dura no máximo `min(timeout de leitura, tempo restante)` e roda numa thread virtual cancelada ao estourar. Não se inicia tentativa com menos de `GEMINI_MIN_ATTEMPT_MS` (2 s) restantes.
- **Repetem** só 429, 503, 504 (`DEADLINE_EXCEEDED`) e timeout de leitura, até `GEMINI_MAX_ATTEMPTS` (3), com espera crescente a partir de `GEMINI_BACKOFF_INITIAL_MS` (1 s, depois 2 s, 4 s…), respeitando `Retry-After`. 400, 404, demais erros, falha de conexão e JSON inválido desistem na hora.
- **Modelo reserva** (`GEMINI_FALLBACK_MODEL`): após falha transitória do principal, tenta o reserva na hora; depois alterna com espera. Erro não recuperável do reserva (ex.: 404) o descarta naquela extração; do principal, encerra. Sem a variável, só o principal é usado. No perfil `dev` o padrão é `gemini-3.5-flash-lite`; em `prod` vem só da variável de ambiente.
- Cada tentativa gera uma linha de log (`Gemini tentativa 2/3 modelo=… resultado=503 duracao=…ms decorrido=…ms`), e a desistência um `WARN` com o motivo (orçamento esgotado, limite de tentativas ou erro não recuperável).
- Pior caso do envio: ~10 s do Textract + 30 s do Gemini + S3.
- **Pendências conhecidas:**
  - a qualidade de extração do modelo reserva ainda precisa ser validada: num teste, o `gemini-3.5-flash-lite` não identificou o nome do aluno em certificados da Udemy;
  - a chamada à IA ocorre dentro da transação de `CertificadoService.submeter`, segurando uma conexão do pool durante toda a espera. A correção prevista é fazer o upload e a extração antes de abrir a transação;
  - pool de conexões em pico: além da conexão presa em cada envio durante a IA, cada aprovação na fila do lock do aluno (ver Saldo do aluno) segura uma conexão por até 5 s. Somados, os dois podem apertar o pool de 10 conexões. Só documentado, sem alteração.

### Autenticação e segurança (RF01, RNF06)
- JWT + Spring Security, RBAC com `ROLE_ALUNO` e `ROLE_COORDENADOR`. Rotas: `/api/aluno/**` só aluno, `/api/coordenacao/**` só coordenador, `/api/usuarios/**` os dois perfis.
- Senhas com BCrypt.
- Respostas de segurança em ProblemDetail (RFC 7807):
  - sem token, token malformado, assinado com outra chave ou expirado → **401** com `WWW-Authenticate: Bearer` (`ProblemDetailAuthenticationEntryPoint`). O `JwtAuthenticationFilter` não rejeita o token: só deixa de autenticar, e o entry point responde;
  - token válido em rota de outro perfil → **403** (`ProblemDetailAccessDeniedHandler`);
  - token válido cujo e-mail não tem cadastro → **401** genérico, sem `codigo`;
  - token válido de conta inativa → **401** com `codigo: "CONTA_INATIVA"` (ver Ativação e inativação de contas);
  - token emitido antes de uma troca ou redefinição de senha → **401** com `codigo: "SESSAO_EXPIRADA"` (ver Invalidação de sessões);
  - senha provisória ainda não trocada → **403** com `codigo: "TROCA_SENHA_OBRIGATORIA"` (ver Troca obrigatória da senha provisória);
  - login com credenciais inválidas → **401** "Credenciais inválidas." (`GlobalExceptionHandler`), inclusive para conta inativa com senha errada;
  - login de conta inativa com a senha correta → **401** com `codigo: "CONTA_INATIVA"` e "Sua conta foi desativada. Procure a coordenação.".
- **A regra final do `SecurityConfig` exige `ROLE_ALUNO` ou `ROLE_COORDENADOR`** (`anyRequest().hasAnyAuthority(...)`), e não só `authenticated()`. Quem está com a senha provisória pendente fica autenticado só com a autoridade `TROCA_SENHA_PENDENTE`, sem role; com `authenticated()`, qualquer rota fora de `/api/auth`, `/api/aluno`, `/api/coordenacao` e `/api/usuarios` ficaria liberada para ele. Para os demais usuários não muda nada (todo token traz uma das duas roles), e sem token continua 401. Não voltar a regra para `authenticated()`.
- **O dispatch para `/error` é liberado** (`dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()`). O redirecionamento interno para `/error` (`sendError` ou exceção que escapa do Spring MVC, como uma falha do banco no `JwtAuthenticationFilter`) acontece depois que a cadeia já limpou o contexto de segurança; sem a liberação, todo erro desse tipo virava 401 e o front-end encerrava a sessão. O acesso direto a `/error` continua exigindo role (`ErrorDispatchIntegrationTest`, com servidor real). Os erros do Spring MVC, inclusive as validações do `PUT /api/usuarios/me/senha`, não passam por `/error`: são tratados no `GlobalExceptionHandler`.
- No front-end, o `SessaoService` encerra a sessão (logout, toast "Sua sessão expirou. Faça login novamente." e redirecionamento) em dois casos:
  - quando o `exp` do JWT chega: há um timer, e o prazo é conferido também a cada navegação e quando a aba volta a ficar visível, porque o navegador atrasa os timers de abas em segundo plano. O token vencido encontrado ao abrir o app é mantido pelo `AuthService` (com `autenticado()` falso) e encerrado com o mesmo aviso na primeira navegação;
  - no primeiro 401, que o `errorInterceptor` repassa ao serviço com o `codigo` do ProblemDetail (lido também do corpo Blob dos downloads).

  O serviço só age enquanto houver token, então o timer e os 401 seguintes (inclusive o do polling do sino) não repetem o aviso. O destino é escolhido pela role da sessão (coordenador → `/coordenacao/login`, senão `/login`), com a URL atual como reserva. Com um `codigo` conhecido (`CONTA_INATIVA` ou `SESSAO_EXPIRADA`), não há toast: `SessaoService.expirar(codigo)` guarda o aviso, e a tela de login o lê uma única vez (`consumirAvisoLogin`) e o mostra em `data-testid="aviso-sessao"`, até a próxima tentativa de entrar. O aviso fica em memória e se perde num F5.
- O `JwtAuthenticationFilter` faz **uma consulta ao banco por requisição autenticada** (`UsuarioRepository.buscarEstadoAcesso`, projeção `EstadoAcessoUsuario(ativo, deveTrocarSenha, sessoesInvalidadasEm)` pelo índice único do e-mail). Ordem das checagens:
  1. token ausente, inválido ou expirado → não autentica, sem consultar o banco;
  2. e-mail sem cadastro → não autentica (401 genérico);
  3. conta inativa → não autentica e grava `MotivoRecusaSessao.CONTA_INATIVA`. Prevalece sobre os itens seguintes: a inativação também invalida as sessões, e o aviso ao aluno deve ser o da conta;
  4. sessão invalidada → não autentica e grava `MotivoRecusaSessao.SESSAO_EXPIRADA` no atributo da requisição, que o `ProblemDetailAuthenticationEntryPoint` transforma no `codigo`;
  5. troca pendente → autoridade `TROCA_SENHA_PENDENTE`;
  6. senão, a role do token.
- **Falha na consulta de estado não vira 401:** a exceção do repositório não é capturada no filtro. Ela segue para o dispatch de `/error` (liberado) e a resposta é **500**; o front mostra o toast de erro e mantém a sessão (`FalhaConsultaEstadoAcessoIntegrationTest`, com servidor real). Não envolver a consulta em `try/catch` que deixe de autenticar: com o banco fora, todos os usuários seriam deslogados.
- Usuários **não** têm autocadastro. Alunos são cadastrados pela coordenação (ver Cadastro de aluno pela coordenação); coordenadores, nesta versão, ainda são carregados direto no banco. Não criar cadastro público de alunos.
- **E-mails são sempre gravados em minúsculas e sem espaços nas pontas**, inclusive em qualquer carga ou script SQL manual (por exemplo, o futuro script de carga inicial do primeiro coordenador). O `LoginRequest` normaliza o e-mail digitado (trim + `toLowerCase(Locale.ROOT)`) e o `findByEmail` compara exatamente: um e-mail gravado com maiúscula nunca consegue logar.
- Não deixar valor padrão de segredo em `application.yml`. Segredo com default só nos arquivos do perfil `dev` ou `test`; em produção, `JWT_SECRET` vem sempre da variável de ambiente.

---

## Regras de negócio

### Máquina de estados do protocolo (RF06)
`ENVIADO → PROCESSANDO_OCR → AGUARDANDO_AUDITORIA | REVISAO_NECESSARIA → APROVADO | REJEITADO`

- Implementada com o enum `StatusProtocolo` e validação na camada de serviço (não há classes do padrão State).
- Como o pipeline é síncrono, o protocolo é gravado **direto** em `AGUARDANDO_AUDITORIA` ou `REVISAO_NECESSARIA`.
- Protocolo `APROVADO` ou `REJEITADO` não aceita nova decisão (HTTP 422 com `codigo: "PROTOCOLO_JA_FINALIZADO"`).
- Motivos de revisão (`MotivoRevisao`): `BAIXA_CONFIANCA_OCR`, `CARGA_HORARIA_NAO_IDENTIFICADA`, `DIVERGENCIA_DADOS_ALUNO`, `TEXTRACT_INDISPONIVEL`.

### Motor de regras (RF05, RF08, RF11, RNF07)
- `RegraCalculoService` depende **apenas** da interface `RegraAproveitamentoStrategy` (padrão **Strategy**). A implementação atual é `RegraPadraoAproveitamentoStrategy`, que trata os dois modos de cálculo.
- A **categoria é escolhida pelo aluno** no envio e pode ser reclassificada pela coordenação.
- Cascata de cálculo:
  1. **piso**: carga lida nula ou abaixo de `horasMinimasComprovante` → 0 h, status `ABAIXO_DO_MINIMO_EXIGIDO`;
  2. **máximo por comprovante**: carga elegível limitada a `horasMaximasComprovante`;
  3. **cálculo**: `PERCENTUAL` (carga elegível × `percentualAproveitamento` / 100) ou `HORAS_FIXAS` (`horasFixasPorComprovante`);
  4. **teto da categoria**: limitado ao saldo `tetoHoras − horas já aprovadas na categoria`. Categoria **sem limite** (`tetoHoras` nulo) pula este passo e nunca gera `TETO_CATEGORIA_EXCEDIDO`; nela, `saldoRestanteCategoria` da simulação vem nulo;
  5. **carga curricular**: limitado ao saldo da `cargaHorariaComplementarExigida` do curso.
- **Frações de hora são sempre truncadas para baixo** (política institucional).
- Status preliminar (`StatusPreliminarSugestao`): `SUGERIDO_APROVADO`, `ABAIXO_DO_MINIMO_EXIGIDO`, `TETO_CATEGORIA_EXCEDIDO`, `CARGA_CURRICULAR_ATINGIDA`.
- O motor **não roda no envio**. Ele roda:
  - em `POST /api/coordenacao/protocolos/{id}/simular-recalculo`, acionado pelo botão "Simular recálculo" na auditoria. Editar categoria ou carga descarta a prévia anterior;
  - em `decidir()` com `APROVAR`, para gravar as horas definitivas.
- Tabela oficial de categorias da FATESG carregada pela migração V3 (23 categorias, eixos ENSINO/PESQUISA/EXTENSAO). Categorias têm soft delete (`ativa`). Restrição `CHECK`: `PERCENTUAL` exige percentual e `HORAS_FIXAS` exige horas fixas.
- **Teto da categoria opcional** (V6): `teto_horas` nulo = sem limite na categoria (o limite da carga curricular continua valendo); quando informado, deve ser positivo. Os dois seminários ("Participação em seminários/simpósios em outras instituições" e "na Fatesg", "Sem restrição" no Anexo A) são sem limite. Monitoria Acadêmica e Projeto de Pesquisa/Iniciação Científica (limite "1" no regulamento = um comprovante de 30 h) mantêm teto 30. Nas telas e no extrato PDF, o teto nulo aparece como "Sem limite".

### Decisão e auditoria (RF07, RF12)
- Ações (`AcaoAuditoria`): `APROVAR`, `REJEITAR` (justificativa obrigatória, senão 422) e `CANCELAR` (não altera status nem move arquivo, mas **registra log**).
- `APROVAR`/`REJEITAR`: atualiza o protocolo, define o avaliador, move o arquivo para `processados/` e registra o log.
- `log_auditoria` é append-only: `usuario_id`, `protocolo_id`, `acao_realizada`, `justificativa`, `ip_origem` (considera `X-Forwarded-For`, via `IpOrigem.de`) e `timestamp`.
- **Data da decisão:** não há coluna própria. Em protocolo `APROVADO` ou `REJEITADO`, `data_atualizacao` (`@UpdateTimestamp`) é a data da decisão, porque a decisão é a última escrita em `protocolo`: o arquivamento altera só o `documento`, e `CANCELAR` não grava o protocolo. Ela alimenta a coluna "Decidido em" e a ordem do Histórico da triagem. Qualquer nova escrita em protocolo finalizado mudaria essa data; o `DecisaoConcorrenteIntegrationTest` garante que o arquivamento não a altera. Registro oficial da decisão: `log_auditoria`.
- **Decisões concorrentes do mesmo protocolo:** controle otimista com `protocolo.versao` (V12, `@Version`), sem versão no corpo da requisição: a decisão é a única escrita em protocolo depois da criação, e o status só avança.
  - Quem lê o protocolo depois do commit da outra decisão recebe o **422** `PROTOCOLO_JA_FINALIZADO`; quem leu antes recebe o **409** `codigo: "DECISAO_CONCORRENTE"` ("Este certificado acabou de ser decidido por outro coordenador. Recarregue a página."). Nos dois casos, nada é gravado.
  - Ordem em `decidir()`, que não deve ser alterada: no `APROVAR`, travar o aluno (ver Saldo do aluno) → calcular as horas → aplicar os setters → `saveAndFlush` → publicar o evento → log → notificação. O flush explícito traz o conflito para um único ponto, traduzido para `DecisaoConcorrenteException`; sem ele, a proteção dependeria do flush automático de uma consulta sem relação com a gravação (hoje, `findByProtocoloId`). O perdedor não publica o evento, então o arquivamento roda uma única vez.
  - `CANCELAR` fica fora do controle: não altera o protocolo nem incrementa a versão, para não derrubar a decisão real de outro coordenador. Concorrente com uma decisão, os dois registros ficam no log. A simulação de recálculo é só leitura e também não participa.
- **Saldo do aluno em aprovações simultâneas:** a versão protege um protocolo, não o saldo. Sem proteção, duas aprovações de protocolos **diferentes** do mesmo aluno leriam o mesmo saldo e ultrapassariam o teto da categoria ou a carga do curso. Por isso, o `APROVAR` trava a linha do aluno (`UsuarioRepository.travarParaDecisao`, com `Propagation.MANDATORY`) imediatamente antes do cálculo. A segunda aprovação espera o commit da primeira e, em READ COMMITTED, calcula com o saldo atualizado; nenhuma das duas é recusada por isso (a segunda pode ficar com 0 h e a notificação "Certificado registrado").
  - **`FOR NO KEY UPDATE` em consulta nativa, nunca `FOR UPDATE`:** ele não conflita com o `FOR KEY SHARE` da verificação de chave estrangeira, então `protocolo`, `notificacao`, `log_auditoria` e `log_usuario` do aluno continuam podendo ser inseridos, e o envio de certificado não espera a decisão. Com `FOR UPDATE`, o envio e a rejeição ficam esperando, e `APROVAR` × `REJEITAR` do mesmo protocolo pode dar deadlock (erro 40P01). A consulta é nativa porque a cláusula do Hibernate 6.6 varia conforme a API: `@Lock`, `find` e `refresh` geram `for no key update`, mas `em.lock` gera `for update`.
  - **Quem trava:** só o `APROVAR`. `REJEITAR` não lê saldo, e o saldo só soma `APROVADO`. `CANCELAR` e a simulação de recálculo também não travam; a prévia da simulação pode ficar defasada, e a aprovação recalcula.
  - **Sem reler o protocolo depois do lock:** o status e a `@Version` já cobrem duas decisões no mesmo protocolo. Reler trocaria o 409 `DECISAO_CONCORRENTE` por 422 nesse caso.
  - **Quem espera quem:** inativação, reativação e troca ou redefinição de senha (`UPDATE` em `usuario`) esperam a decisão, e vice-versa. O lock dura até o commit e não inclui o S3, porque o arquivamento roda depois dele. Leituras, inclusive a do `JwtAuthenticationFilter`, nunca esperam. Decisões de alunos diferentes não se bloqueiam.
  - **Limite de espera de 5 s fixos:** `limitarEsperaDeLock` usa `set_config('lock_timeout', '5000ms', true)`, que vale só até o fim da transação; o hint `jakarta.persistence.lock.timeout` é ignorado no PostgreSQL. Como o limite também alcança o `UPDATE` do protocolo, a `PessimisticLockingFailureException` é capturada no lock e no `gravarDecisao` e vira `DecisaoEmAndamentoException`: **409** `codigo: "DECISAO_EM_ANDAMENTO"` ("Outra decisão deste aluno está em andamento. Tente novamente em instantes."), sem nada gravado. O código não está em `CODIGOS_TRATADOS_PELA_TELA`, então o front mostra o toast, e o coordenador pode tentar de novo.
- **Arquivamento no S3 após o commit:** `decidir()` não mexe no S3 nem no `path`; só publica o `DocumentoDecididoEvent`. O `ArquivamentoDocumentoListener` (`@TransactionalEventListener(AFTER_COMMIT)`) faz, nesta ordem:
  1. `S3Service.copiarParaProcessados`;
  2. grava o novo `path` numa transação nova (`REQUIRES_NEW`);
  3. `S3Service.excluir` da origem em `a-processar/`.

  Se a decisão sofrer rollback, o listener não roda. Se uma etapa falhar depois do commit, a decisão continua valendo (HTTP 200), o listener registra um `ERROR` com protocolo, documento e etapa (`copia`, `atualizacao_path` ou `exclusao_origem`) e para. O `path` gravado sempre aponta para um objeto que existe: o antigo se a falha foi na cópia ou na gravação, o novo se foi na exclusão (nesse caso sobra uma cópia em `a-processar/`).
- **Melhoria futura conhecida:** não há nova tentativa automática do arquivamento. A correção é manual, a partir do log. A solução prevista é um `@Scheduled` de reconciliação que busque protocolos `APROVADO`/`REJEITADO` com documento ainda em `a-processar/` e repita as três etapas (a cópia é idempotente).

### Trilha de ações sobre usuários (LGPD)
- Ações sensíveis sem vínculo com protocolo ficam na tabela `log_usuario` (V7), separada do `log_auditoria`, que continua exigindo `protocolo_id`. Colunas: `autor_id` (quem fez), `usuario_alvo_id` (sobre quem; opcional no esquema, mas preenchido em todas as ações atuais), `acao`, `detalhe` (texto livre, nulo nas ações atuais), `ip_origem` e `timestamp`. FKs para `usuario` sem cascata; índices `(usuario_alvo_id, timestamp DESC)` e `(autor_id, timestamp DESC)`.
- **Append-only:** entidade `LogUsuario` com `@Immutable` e sem setters; o `LogUsuarioRepository` estende `Repository` e expõe só `save` e consulta, sem update nem delete.
- Ações (`AcaoUsuario`), validadas no banco pelo CHECK `ck_log_usuario_acao`:
  - `SENHA_ALTERADA`: troca da própria senha, com autor = alvo;
  - `EXTRATO_PDF_BAIXADO` e `EXTRATO_CSV_BAIXADO`: download do extrato pela coordenação, com autor = coordenador e alvo = aluno;
  - `ALUNO_CADASTRADO` (V8): cadastro de aluno pela coordenação, com autor = coordenador e alvo = aluno criado;
  - `SENHA_REDEFINIDA` (V9): redefinição da senha de um aluno pela coordenação, com autor = coordenador e alvo = aluno;
  - `CONTA_INATIVADA` e `CONTA_REATIVADA` (V11): inativação e reativação da conta de um aluno pela coordenação, com autor = coordenador e alvo = aluno; só quando o estado muda (a chamada idempotente não gera log).

  Novo valor exige atualizar o CHECK numa migração (a V8, a V9 e a V11 recriaram o `ck_log_usuario_acao`; as migrações anteriores não são editadas).
- **Nunca** gravar senha, hash ou token no log. O `LogUsuarioService` não recebe o `AlterarSenhaRequest` nem a senha provisória.
- **O que não é registrado:** o aluno baixando o próprio extrato (é o titular acessando os próprios dados) e as tentativas que falham com 404 ou 422.
- O IP é extraído nos controllers por `IpOrigem.de(request)` (primeiro valor do `X-Forwarded-For`, senão o endereço remoto). Os serviços recebem só `String ipOrigem`, sem depender da API de servlet.
- **Falha do log desfaz a ação:** `LogUsuarioService.registrar` usa `Propagation.MANDATORY`, na mesma transação da ação, como as notificações (RF14):
  - se o log falhar na troca de senha, a nova senha sofre rollback e a resposta é 500;
  - se o log falhar no cadastro de aluno, o aluno não é criado e a resposta é 500 (sem a senha);
  - se o log falhar na redefinição de senha, o hash e a flag continuam como estavam e a resposta é 500 (sem a senha);
  - se o log falhar na inativação ou na reativação, a conta continua no estado anterior e a resposta é 500;
  - no download pela coordenação, o log é gravado antes de gerar o arquivo. Por isso os métodos `ExtratoService.exportarPdf/exportarCsv(alunoId, emailCoordenador, ipOrigem)` são `@Transactional` de escrita (os do aluno continuam `readOnly`). Se o log falhar, o arquivo não é entregue (500); se a geração falhar, o log também sofre rollback.
- Não há endpoint nem tela para consultar o `log_usuario` nesta versão.
- **Limitações conhecidas:**
  - o `X-Forwarded-For` é aceito sem proxy confiável, então o IP pode ser falsificado pelo cliente (mesmo comportamento do `log_auditoria`);
  - não há política de retenção nem expurgo dos registros (o IP também é dado pessoal).

### Cadastro de aluno pela coordenação
- `POST /api/coordenacao/alunos` (só `ROLE_COORDENADOR`; `CoordenacaoAlunoController` → `CadastroAlunoService`), corpo `CadastrarAlunoRequest` com `nome`, `email`, `matricula` e `cursoId`. O aluno é sempre criado com `ROLE_ALUNO`: não há campo de perfil, e um `role` no corpo é ignorado.
- **Normalização** no construtor compacto do record, antes da Bean Validation (os tamanhos valem para o valor já normalizado): trim nos três textos e e-mail em minúsculas (`Locale.ROOT`). Validações: obrigatórios, nome ≤ 150, e-mail válido ≤ 180, matrícula ≤ 30 com `^[A-Za-z0-9./-]+$` (sem restringir a dígitos) → 400 com `errors`.
- **Recusas com 422** (nunca 401), via `CampoRegraNegocioException`, que traz o mesmo mapa `errors` do 400 com o campo (`email`, `matricula` ou `cursoId`):
  - e-mail ou matrícula já cadastrados, comparados ignorando maiúsculas (`existsBy…IgnoreCase`), o que também pega registros antigos gravados com maiúscula;
  - cadastro concorrente: a violação de `uk_usuario_email`/`uk_usuario_matricula` no `saveAndFlush` é traduzida pelo nome da constraint; outra violação segue como 500;
  - curso inexistente ("Curso não encontrado.", 422 e não 404, porque é um campo do corpo).
- **Senha provisória** (`GeradorSenhaProvisoria`, `SecureRandom`): 12 caracteres alfanuméricos, ao menos 1 letra e 1 número (passa na regra da troca de senha), sem `0`, `O`, `o`, `1`, `l` e `I`. Só o hash BCrypt é gravado.
- A senha em texto puro existe **somente** na resposta **201** (`AlunoCadastradoResponse`: `id`, `nome`, `email`, `matricula`, `cursoId`, `cursoNome`, `senhaProvisoria`), com `Cache-Control: no-store`. O `toString` do record a mascara; ela nunca vai para log, `log_usuario`, outra resposta ou mensagem de exceção (há teste que captura a saída do console).
- Registro `ALUNO_CADASTRADO` no `log_usuario` na mesma transação (ver Trilha de ações sobre usuários).
- O aluno nasce com `deve_trocar_senha = TRUE`: no primeiro acesso, só consegue trocar a senha provisória (ver Troca obrigatória da senha provisória).

### Redefinição de senha pela coordenação
- `POST /api/coordenacao/alunos/{alunoId}/redefinir-senha` (só `ROLE_COORDENADOR`; `CoordenacaoAlunoController` → `ContaAlunoService`), sem corpo. O `{alunoId}` na rota segue o padrão de `/{alunoId}/extrato`; é POST porque cada chamada gera uma senha diferente.
- Só redefine senha de `ROLE_ALUNO`. Id inexistente ou de coordenador → **404** com a mesma mensagem ("Aluno não encontrado: id=…"), sem revelar que o id existe. O coordenador troca a própria senha em Ajustes.
- Conta inativa → **422** "Conta inativa. Reative a conta antes de redefinir a senha." (a senha gerada não serviria para entrar). O item some do menu "⋮" das linhas inativas.
- Gera a senha com o mesmo `GeradorSenhaProvisoria`, grava só o hash, liga `deve_trocar_senha`, grava `sessoes_invalidadas_em` e registra `SENHA_REDEFINIDA` no `log_usuario` na mesma transação. Só altera `senha_hash`, `deve_trocar_senha` e `sessoes_invalidadas_em`: protocolos, documentos, horas e notificações do aluno ficam intactos, e nenhuma notificação é gerada.
- Resposta **200** `SenhaRedefinidaResponse` (`id`, `nome`, `email`, `matricula`, `senhaProvisoria`) com `Cache-Control: no-store`, mesmas proteções da senha do cadastro (`toString` mascarado, fora de logs e exceções, teste com captura do console).
- Sessão do aluno aberta no momento da redefinição: a chamada seguinte do token antigo recebe **401 `SESSAO_EXPIRADA`** (a sessão invalidada prevalece sobre a troca pendente), e o front volta ao login com o aviso. O aluno entra com a senha nova e cai na troca obrigatória. Dois coordenadores redefinindo ao mesmo tempo: vale a última gravação, as duas ficam no log, e a primeira senha exibida deixa de valer.

### Troca obrigatória da senha provisória
- Coluna `usuario.deve_trocar_senha` (V9, `BOOLEAN NOT NULL DEFAULT FALSE`). Liga no cadastro de aluno e na redefinição de senha; desliga no `PUT /api/usuarios/me/senha` bem-sucedido. **Todos os usuários existentes antes da V9 ficaram com FALSE de propósito**, inclusive alunos cadastrados na etapa 3: nenhum usuário existente foi obrigado a trocar a senha. O `DEFAULT FALSE` também vale para `INSERT` manual que não cite a coluna (como o futuro script de carga do primeiro coordenador).
- **Bloqueio no back-end:** com a flag ligada, o `JwtAuthenticationFilter` autentica o usuário só com `TROCA_SENHA_PENDENTE` (constantes em `TrocaSenhaObrigatoria`), e o `SecurityConfig` libera para ela apenas `PUT /api/usuarios/me/senha`. Todo o resto responde **403** com `codigo: "TROCA_SENHA_OBRIGATORIA"` e `detail` "Troque a senha provisória para continuar." (nunca 401, que encerraria a sessão no front). O 403 de role trocada continua sem `codigo`.
- A troca continua exigindo a senha atual (a provisória): reaproveita o mesmo endpoint e as mesmas validações, e impede quem tem um token antigo, depois de uma redefinição, de assumir a conta.
- A troca invalida o token em uso: o `PUT` devolve um **token novo** (200 `TokenResponse`, ver Ajustes), que já tem acesso total, sem novo login. O token antigo passa a receber 401 `SESSAO_EXPIRADA`.
- O login informa a troca em `TokenResponse.trocaSenhaObrigatoria`.
- **Recuperação de emergência** (por exemplo, coordenador com a flag ligada por engano e sem a senha): `UPDATE usuario SET deve_trocar_senha = FALSE WHERE email = '...';`. Vale na requisição seguinte, sem novo login. Nenhum fluxo da aplicação liga a flag de um coordenador.
- **Front-end:** o `AuthService` guarda a flag do login em `localStorage` (`tcc_troca_senha`, para o F5) e a expõe em `trocaSenhaObrigatoria`; `logout()` a limpa.
  - `alunoGuard`/`coordenadorGuard` mandam para `/trocar-senha` quando a flag está ligada; o `trocaSenhaGuard` dessa rota manda para o login sem sessão válida e para o início do perfil sem troca pendente. Login e `/acesso-negado` não têm guard: não há laço de redirecionamento.
  - `/trocar-senha` (`TrocaSenhaObrigatoriaComponent`, em `features/shared`) fica **fora dos layouts**: sem menus, sino ou polling. A única chamada à API é o `PUT` da senha. Usa o `<app-ajustes [obrigatorio]="true">`, que troca os textos e emite `senhaAlterada`; a página então vai para o início do perfil (a flag já foi desligada pelo token novo, aplicado no `UsuarioService`). Tem "Sair".
  - O `errorInterceptor` trata o 403 com esse `codigo` chamando `SessaoService.exigirTrocaSenha()` (liga a flag e navega para `/trocar-senha`, sem toast, mesmo em requisição silenciosa). Nos downloads, o corpo chega como Blob e é lido antes da decisão; o `ExtratoService` não mostra o próprio toast nesse caso. Se a flag local se perder, o primeiro 403 a religa.

### Invalidação de sessões
- Coluna `usuario.sessoes_invalidadas_em` (V10, `TIMESTAMP WITH TIME ZONE`, nula). **Todos os usuários existentes ficaram com NULL de propósito**: sem valor, não há comparação, e ninguém foi deslogado pela migração. `INSERT` manual que não cite a coluna também nasce nulo. É a única coluna com fuso: guarda o instante absoluto, sem depender do fuso da JVM nem da sessão do banco (as demais são `TIMESTAMP` gravadas no fuso da JVM).
- Gravada com `clock.instant()` (o mesmo relógio da JVM que emite os tokens; nunca o `now()` do banco, cujo relógio pode divergir):
  - na troca da própria senha (Ajustes e troca obrigatória), para qualquer perfil;
  - na redefinição pela coordenação;
  - na inativação, para um token copiado antes não voltar a valer na reativação.
- **Regra:** token com `iat` anterior a `sessoes_invalidadas_em` truncado para segundos → 401 `SESSAO_EXPIRADA` (`EstadoAcessoUsuario.sessaoInvalidada`). O `iat` do JWT tem precisão de segundos; sem o truncamento, o token novo, emitido no mesmo segundo da troca, seria recusado e o usuário cairia logo depois de trocar a senha. Token sem `iat` é recusado quando há valor gravado.
- **Janela residual de até 1 s, aceita:** um token antigo emitido no mesmo segundo da troca, mas antes dela, continua valendo. Exigiria um login menos de 1 s antes da troca. Os testes usam `TokenDeTeste` (token assinado com a chave do teste e `iat` controlado) para não cair nessa janela; `JwtAuthenticationFilterTest` cobre os limites (999 ms aceito, 1000 ms recusado).
- `Usuario` tem `@DynamicUpdate`: o `UPDATE` grava só as colunas alteradas, para gravações concorrentes de campos diferentes do mesmo usuário não se sobrescreverem.
- Efeito: trocar a própria senha encerra as sessões em outros navegadores e dispositivos. Outra aba do mesmo navegador continua, porque o `AuthService` lê o token do `localStorage` a cada requisição.
- **Recuperação de emergência** (por exemplo, valor gravado errado por script): `UPDATE usuario SET sessoes_invalidadas_em = NULL WHERE email = '...';`. Vale na requisição seguinte; tokens ainda não expirados voltam a valer.

### Ativação e inativação de contas
- Coluna `usuario.ativo` (V11, `BOOLEAN NOT NULL DEFAULT TRUE`). **Todos os usuários existentes ficaram ativos**, e `INSERT` manual que não cite a coluna também nasce ativo. No `Usuario`, `@Builder.Default` com `true`: sem ele, todo usuário criado pelo builder (cadastro de aluno, testes) nasceria inativo.
- `POST /api/coordenacao/alunos/{alunoId}/inativar` e `/reativar` (só `ROLE_COORDENADOR`; `CoordenacaoAlunoController` → `ContaAlunoService`), sem corpo, no padrão do `redefinir-senha`. Resposta **200** `StatusContaResponse` (`id`, `nome`, `email`, `matricula`, `ativo`).
- **Só contas de `ROLE_ALUNO`:** id inexistente ou de coordenador → **404** "Aluno não encontrado: id=…", inclusive o do próprio coordenador. Nenhum outro caminho da aplicação altera `ativo`, então nenhum coordenador pode ser inativado (só por SQL manual).
- **Idempotente:** inativar conta já inativa (ou reativar conta ativa) responde 200 com o estado atual, sem novo log. O `UPDATE` condicional (`UsuarioRepository.inativarAluno/reativarAluno`, com `role = ROLE_ALUNO` e o estado oposto no `WHERE`, `flushAutomatically` e `clearAutomatically`) devolve 1 só para quem mudou o estado; por isso duas chamadas simultâneas geram um único log. Log `CONTA_INATIVADA`/`CONTA_REATIVADA` na mesma transação, com o IP extraído no controller.
- A inativação grava `sessoes_invalidadas_em`. A reativação devolve o acesso **com a mesma senha** (não gera senha nova), mas exige novo login: tokens anteriores à inativação recebem 401 `SESSAO_EXPIRADA`.
- **Bloqueio imediato:** a próxima requisição de uma sessão aberta recebe 401 `CONTA_INATIVA` (ver a ordem do `JwtAuthenticationFilter`), inclusive o polling do sino, os downloads (código lido do Blob) e a tela `/trocar-senha`. O front encerra a sessão sem toast e a tela de login mostra "Sua conta foi desativada. Procure a coordenação.". Uma requisição que já passou pelo filtro (por exemplo, um envio de certificado em andamento) termina normalmente.
- **Login sem enumeração de contas:** o `CustomUserDetailsService` não marca a conta como desabilitada, porque o `DaoAuthenticationProvider` conferiria isso antes da senha. O `AuthController` confere `ativo` só depois de o `authenticate` aprovar a senha e lança `ContaInativaException` → 401 com `codigo: "CONTA_INATIVA"`. Senha errada continua "Credenciais inválidas.", exista a conta ou não. No front, a mensagem aparece uma única vez, no erro do formulário.
- **A inativação não apaga nem altera dados:** protocolos, documentos, horas, notificações e histórico ficam intactos. Efeitos:
  - triagem e auditoria: os protocolos do aluno inativo continuam na fila e podem ser decididos (a notificação é gerada normalmente);
  - listagem de alunos: o inativo continua aparecendo, com `ativo` no `AlunoResumoResponse` e o badge "Inativa"; não há filtro por estado da conta;
  - painéis e faixas: o inativo continua contando (inativar não é excluir);
  - extratos: a coordenação continua baixando PDF e CSV; o aluno inativo não consegue (401);
  - cadastro: e-mail e matrícula do inativo continuam ocupados;
  - redefinição de senha: 422.
- **Recuperação de emergência** (por exemplo, conta inativada por engano, ou um coordenador inativado por SQL manual): `UPDATE usuario SET ativo = TRUE WHERE email = '...';`. Vale na requisição seguinte. O usuário precisa entrar de novo, porque a inativação gravou `sessoes_invalidadas_em`; para liberar também os tokens antigos, zerar essa coluna (ver Invalidação de sessões).

### Notificações (RF14)
- **Somente na plataforma, sem e-mail.** Tabela `notificacao` (V5), uma por `(protocolo_id, tipo)`. Destinatário: o aluno dono do protocolo.
- Geradas por `NotificacaoService` com `Propagation.MANDATORY`, na mesma transação da mudança de status:
  - `submeter()` com status `REVISAO_NECESSARIA` → `REVISAO_NECESSARIA`, título "Certificado em análise" (mensagem genérica "está em análise pela coordenação"; em `DIVERGENCIA_DADOS_ALUNO`, avisa que o nome não confere com o cadastro). Notificações antigas mantêm o texto anterior ("Certificado em análise manual");
  - `decidir()` com `APROVAR` → `APROVADO`, título "Certificado aprovado", com as horas aproveitadas. Com 0 h, o título passa a ser "Certificado registrado" e o texto vem do `StatusPreliminarSugestao` calculado pelo motor (`CARGA_CURRICULAR_ATINGIDA`, `TETO_CATEGORIA_EXCEDIDO`, `ABAIXO_DO_MINIMO_EXIGIDO`, ou `SUGERIDO_APROVADO` quando a carga aproveitável truncada ficou abaixo de 1 h);
  - `decidir()` com `REJEITAR` → `REJEITADO` com a justificativa. `CANCELAR` não notifica.
- Título e mensagem são gravados prontos no momento do evento; depois disso só muda a leitura (`lida`, `data_leitura`).
- Endpoints (`/api/aluno/notificacoes`, só `ROLE_ALUNO`, sempre filtrados pelo usuário do token): `GET ?limite=` (1 a 50, padrão 10), `GET /nao-lidas/contagem`, `PATCH /{id}/lida` (204; notificação de outro aluno → 404) e `PATCH /lidas`.

### Situação do aluno (apto × pendente)
- **Apto** = curso com `cargaHorariaComplementarExigida` > 0 e soma das horas `APROVADO` ≥ essa carga. Aluno sem curso ou com carga 0 é **pendente**. Regra única em `SituacaoAluno.de` e nas condições JPQL `CONDICAO_APTO`/`CONDICAO_PENDENTE` do `UsuarioRepository`.
- Usada pela listagem de alunos, pelo extrato e pelos dois painéis. No painel da coordenação, aptos = faixa `CONCLUIDO` da consulta de faixas (ver abaixo), que repete a regra em SQL nativo; um teste de integração garante que bate com a listagem filtrada por situação.

### Painéis (dashboards)
- **Um endpoint por painel**, só com consultas agregadas (sem N+1, número de consultas fixo):
  - `GET /api/aluno/dashboard` (`AlunoDashboardService`): 3 consultas (aluno, curso e `CategoriaAtividadeRepository.listarProgressoDoAluno`). Esta última parte das categorias com `left join` nos protocolos do aluno e soma, por categoria, as horas `APROVADO` e a quantidade de certificados não decididos (`emAnalise`). Traz todas as categorias ativas, mesmo sem envios, e as inativas com horas **ou** com certificados em análise. Total, percentual e horas por eixo (sempre os 3 eixos, só informativos) saem dessa lista, truncados para baixo. `situacao` vem de `SituacaoAluno.de`. Aluno sem curso continua com 422.
  - Por categoria: `horasRestantes` (teto − horas, nunca negativo; nulo sem limite), `limiteAtingido` e `limiteComprovantes` (teto ÷ `horasFixasPorComprovante`, só em `HORAS_FIXAS` e quando a divisão é exata). O front mostra "(1 comprovante)" quando vale 1, caso de Monitoria, Projeto de Pesquisa e Acessibilidade e Inclusão.
  - `GET /api/coordenacao/dashboard` (`CoordenacaoDashboardService`): 5 consultas. Status e motivo agrupados; faixas de progresso (`FaixaProgresso`) em SQL nativo; as 10 categorias com mais horas aprovadas (`Limit`, empate por nome, inativas incluídas); e envios por mês.
- **Faixas:** percentual truncado das horas aprovadas sobre a carga exigida, nas faixas 0–25, 25–50, 50–75, 75–99 e `CONCLUIDO`. Aluno sem curso ou com carga ≤ 0 fica em `SEM_CARGA_DEFINIDA`, mostrado à parte e fora do gráfico; nos cartões, ele conta como pendente.
- **Desempenho da IA:** "direto para auditoria" = `motivo_revisao` nulo. O motivo não é apagado na decisão, então o histórico inteiro conta, inclusive os certificados já aprovados ou rejeitados. As revisões por motivo vêm sempre com os 4 motivos.
- **Envios por mês:** últimos 12 meses no fuso `America/Sao_Paulo`, com o `Clock`. `data_envio` é `TIMESTAMP` sem fuso, e o Hibernate grava o `Instant` convertido pelo fuso da JVM; por isso os limites de cada mês vão como parâmetro `Instant` numa única consulta (`ProtocoloRepositoryImpl.contarEnviosPorPeriodo`, 12 `sum(case …)`), e não com `date_trunc` no SQL.

### Extrato individual do aluno (RF13)
- **PDF e CSV, sem relatório de turma** (não há vínculo de turma no modelo). Gerado sob demanda, em memória; **não** é salvo no S3.
- Endpoints:
  - `GET /api/coordenacao/alunos?termoBusca=&situacao=APTO|PENDENTE&page=&size=` → `Page<AlunoResumoResponse>` ordenada por nome. Horas aprovadas por subconsulta correlacionada: 2 SQLs por página (dados + contagem), sem N+1;
  - `GET /api/coordenacao/alunos/{alunoId}/extrato` → extrato de qualquer aluno; id inexistente ou de coordenador → 404;
  - `GET /api/aluno/extrato` → extrato do próprio aluno (identificado pelo token, sem id na rota);
  - `GET /api/coordenacao/alunos/{alunoId}/extrato/csv` e `GET /api/aluno/extrato/csv` → mesmo extrato em CSV, com as mesmas regras de acesso e de 404.
  - Resposta `application/pdf` ou `text/csv;charset=UTF-8`, `Content-Disposition: attachment; filename="extrato-{matricula}-{yyyyMMdd}.pdf"` (ou `.csv`; sem matrícula: `extrato-aluno-{id}-…`) e `Cache-Control: no-store`. O CORS expõe `Content-Disposition` para o front-end ler o nome.
- Conteúdo: dados do aluno (nome, matrícula, curso), resumo (carga exigida, horas aprovadas, saldo nunca negativo, % concluído, situação), horas por eixo (os três sempre presentes), horas por categoria (com teto, ou "Sem limite") e todos os certificados em ordem de envio (data, categoria, status, horas só quando `APROVADO`, avaliador, justificativa). Rodapé com data de emissão e "Página X de Y"; cabeçalho da tabela repetido em cada página. Horas truncadas para baixo.
- Status no PDF e no CSV, para aluno e coordenação: `APROVADO` → "Aprovado", `REJEITADO` → "Rejeitado" e os demais (`ENVIADO`, `PROCESSANDO_OCR`, `AGUARDANDO_AUDITORIA`, `REVISAO_NECESSARIA`) → "Em análise". O extrato nunca mostra o motivo da revisão; o detalhe fica na triagem.
- CSV (`ExtratoCsvGenerator`, escrito à mão, sem biblioteca): uma linha por certificado em ordem de envio, com as colunas Matrícula, Nome, Curso, Data de envio (`dd/MM/yyyy HH:mm`), Categoria, Eixo, Status, Horas aproveitadas (só quando `APROVADO`), Avaliador e Justificativa. Aluno sem certificados → só o cabeçalho. Compatível com o Excel em português: UTF-8 com BOM, separador `;`, CRLF e aspas (duplicadas internamente) em campos com `;`, aspas ou quebra de linha. Campos ausentes (curso, avaliador, justificativa) ficam vazios. Proteção contra injeção de fórmula: nos campos de texto (matrícula, nome, curso, categoria, avaliador, justificativa), valores que começam com `=`, `+`, `-`, `@`, tabulação ou `\r` recebem o prefixo `'`.
- `ExtratoService` monta o `ExtratoAluno` com 4 consultas, independentemente do número de certificados; `ExtratoPdfGenerator` e `ExtratoCsvGenerator` só escrevem, com os mesmos rótulos de status, eixo e situação (`RotulosExtrato`). Datas no fuso `America/Sao_Paulo` via `Clock` (`ClockConfig`).
- Biblioteca: **OpenPDF 2.4.0** (LGPL 2.1 / MPL 2.0, pacote `com.lowagie`). A linha 3.x foi descartada porque traz o `brotli4j` com binário nativo escolhido pelo SO do build. Fonte **Liberation Sans** (SIL OFL) embutida com `Identity-H`, vinda do `openpdf-fonts-extra` (com exclusão do `openpdf-core-modern`, que duplicaria o núcleo).
- Front-end: botões "Extrato PDF" e "Extrato CSV" lado a lado nas três telas; enquanto um formato é gerado, os dois ficam desabilitados. `ExtratoService` baixa como blob (token pelo `authInterceptor`), nomeia pelo `Content-Disposition` e salva via `DownloadArquivoService`. A requisição usa `SILENCIAR_TOAST_ERRO` (o corpo de erro chega como Blob) e o serviço mostra o próprio toast; 401 continua com o `errorInterceptor`.
- O download de extrato pela coordenação (PDF e CSV) é registrado no `log_usuario`; o do próprio aluno, não (ver Trilha de ações sobre usuários).

---

## Funcionalidades por perfil

### Aluno (`/aluno`)
- `dashboard` (barras em Tailwind, sem biblioteca):
  - barra de progresso geral (horas aprovadas × exigidas), que fica verde com o destaque "Carga horária concluída" quando o aluno está apto; sem horas, mostra um convite para enviar certificado;
  - resumo informativo por eixo (Ensino, Pesquisa, Extensão);
  - todas as categorias agrupadas por eixo (`CategoriaProgressoComponent`): "Xh de Yh · restam Zh"; ao atingir o teto, barra cheia e "Completo"; sem limite, "Xh · sem limite", sem barra; "(1 comprovante)"; "N em análise", sem motivo nem status interno; "· inativa"; categorias sem horas e sem certificados em análise com visual discreto;
  - botões "Extrato PDF" e "Extrato CSV" (RF13).
- `upload`: seleção de categoria (combobox com busca) e arquivo PDF/PNG/JPEG de até 5 MB. Durante o envio, a janela modal `<app-overlay-carregamento>` (`shared/components`) bloqueia a tela, prende o foco e mostra "Enviando arquivo... X%" até o upload chegar a 100% e, depois, "Analisando o certificado com IA... isso pode levar até 1 minuto."; abre e fecha só pelo signal `enviando`.
  - Sucesso (qualquer 201, inclusive `REVISAO_NECESSARIA`): sem toast e sem navegação automática. O overlay fecha (com `detectChanges` explícito, para devolver o foco antes) e abre o `<app-envio-concluido-modal>` (`features/aluno/upload-certificado`), com a mensagem única "Certificado enviado com sucesso! Ele será analisado e você pode acompanhar o status no histórico.", sem diferenciar por motivo. Botões "Enviar outro certificado" (principal, com o foco inicial) e "Ver histórico", empilhados no celular. Sem botão X; clique no fundo não faz nada; o Tab alterna entre os dois botões; Esc equivale a "Enviar outro certificado".
  - "Enviar outro certificado" limpa o formulário (categoria, arquivo, inclusive o `value` do input via `ViewChild`, progresso e `erroArquivo`) e leva o foco ao campo de categoria (`CategoriaSelectComponent.focar()`). "Ver histórico" navega para `/aluno/historico`.
  - Erro: o overlay fecha, o toast vem do `errorInterceptor`, a modal de sucesso não abre e o formulário continua preenchido para nova tentativa.
  - A inscrição do envio usa `takeUntilDestroyed`: saindo da tela durante a análise, a resposta é ignorada.
- `historico`: lista cronológica com status, dados extraídos e parecer. O aluno pode abrir o próprio arquivo (Presigned URL); arquivo de outro aluno → 404. A categoria vem junto com os protocolos (`@EntityGraph` em `findByAlunoIdOrderByDataEnvioDesc`): 2 consultas, independentemente do número de certificados.
  - Status simplificado (`statusAlunoLabel`, `statusAlunoBadgeClass` e `mensagemRevisaoAluno` em `status.util.ts`): todo status não decidido aparece como "Em análise", com o mesmo badge. O motivo da revisão não é exibido, exceto `DIVERGENCIA_DADOS_ALUNO` enquanto em análise ("O nome no certificado não confere com o seu cadastro."). Como o `motivoRevisao` não é apagado na decisão, a mensagem é filtrada pelo status. As telas da coordenação continuam com `statusLabel`/`motivoRevisaoLabel` detalhados.
- Sino de notificações na `nav-bar` (`SinoNotificacoesComponent`, projetado só no layout do aluno): contador de não lidas ("9+" acima de 9), dropdown com as 10 mais recentes, marcar uma ou todas como lidas, e clique levando a `/aluno/historico`. Polling da contagem a cada 30 s via `NotificacoesAlunoService`, pausado com a aba oculta e encerrado ao destruir o layout (logout ou 401). As falhas do polling não geram toast (`SILENCIAR_TOAST_ERRO` no `errorInterceptor`).

### Coordenação (`/coordenacao`)
- `dashboard`: cartões de totais por status e barra de alunos aptos × pendentes, seguidos de gráficos Chart.js, cada um num `<app-cartao-painel>` com esqueleto ao carregar e mensagem de estado vazio:
  - rosca da situação dos certificados (aguardando auditoria, revisão necessária, aprovados e rejeitados);
  - colunas de alunos por faixa de progresso, com os sem carga definida informados à parte;
  - barras horizontais das 10 categorias com mais horas aprovadas, com as inativas marcadas; nomes longos quebram em até 2 linhas e são abreviados com reticências no fim (`quebrarRotulo`), com o nome completo no tooltip;
  - colunas de envios nos últimos 12 meses;
  - desempenho da IA: percentual que foi direto para auditoria e barras por motivo de revisão.
- `triagem`: fila paginada com filtros por status e categoria e busca por nome ou matrícula, mais a aba Histórico (split-screen somente leitura). Aluno, categoria e avaliador vêm junto com os protocolos (`@EntityGraph` em `buscarPorFiltros`, com `countQuery` explícito): 2 consultas por página.
  - Ordem definida em `ProtocoloTriagemService.listarTriagem`, pelo filtro de status: só `APROVADO`/`REJEITADO` (Histórico) → decisão mais recente primeiro (`dataAtualizacao` e `id` decrescentes); qualquer outro filtro, inclusive misto (Fluxo Regular e Exceções) → quem enviou primeiro no topo (`dataEnvio` crescente).
  - **O `sort` enviado pelo cliente é ignorado em todas as abas; só `page` e `size` são aproveitados.** A ordem é regra do domínio, e o parâmetro repassado ao JPQL permitia ordenar por qualquer atributo alcançável da entidade, como `aluno.senhaHash`, e respondia 500 para campo inexistente. A listagem de alunos também descarta o `sort` (`AlunoListagemService`).
  - O desempate por `id` evita repetição causada por datas iguais. A paginação por offset continua sujeita a um deslocamento: se outro coordenador decidir enquanto alguém navega no Histórico, o novo item entra no topo e o último da página reaparece na seguinte. Risco aceito numa tela de consulta.
  - **Estado da fila na URL** (as três abas): `aba` (`regular`, `excecoes`, `historico`), `pagina` (a partir de 1; o back-end continua a partir de 0), `busca` e `categoria` (id). Valores padrão são omitidos, então a fila sem filtros continua em `/coordenacao/triagem`. Toda mudança usa `replaceUrl` (o voltar do navegador não percorre páginas nem abas). Assim a fila sobrevive ao F5, ao voltar do navegador e à URL copiada. O link "Triagem" do menu, sem parâmetros, começa do padrão.
  - Leitura, escrita e validação só no utilitário `estado-triagem.ts` (`features/coordenacao/triagem`): aba desconhecida → regular; página não inteira, ≤ 0 ou acima do limite do `Pageable` → 1; categoria inválida → sem filtro; busca com trim e no máximo 100 caracteres (o campo tem `maxlength`); parâmetro repetido → padrão. A triagem corrige a URL com `replaceUrl` antes de listar. Categoria fora das ativas (`listarAtivas`) também é descartada, e a página volta para 1.
  - Trocar de aba, de categoria ou de busca volta para a página 1; trocar de aba mantém a busca e a categoria. Clicar na aba atual só recarrega a lista.
  - **Página que deixou de existir** (último item decidido, decisões de outros coordenadores ou página digitada a mais): resposta com `content` vazio e `number > 0` leva à última página existente (`totalPages − 1`), com a URL corrigida; sem protocolos, fica na página 1 com "Nenhum protocolo nesta fila.". Depende de o back-end responder 200 com lista vazia e `totalPages` correto para página fora do intervalo (`TriagemOrdenacaoIntegrationTest`).
  - Abrir um protocolo leva os parâmetros para a URL da auditoria (`/coordenacao/protocolos/{id}?aba=…`).
- `protocolos/:id`: split-screen com o documento à esquerda e o formulário à direita, simulação do recálculo, Aprovar/Rejeitar/Cancelar e atalhos "Extrato PDF" e "Extrato CSV" do aluno (usam o `alunoId` do `SplitScreenResponse`).
  - "Voltar para a fila" e o sucesso de Aprovar, Rejeitar e Cancelar voltam para a triagem com a mesma aba, página, busca e categoria, repassando só esses quatro parâmetros, já validados (`parametrosDaFila`). Sem parâmetros (acesso direto), vão para `/coordenacao/triagem`. Se a decisão esvaziou a página, a triagem leva à anterior. As recusas 409/422 não navegam (ver abaixo); depois de "Recarregar", o "Voltar para a fila" também mantém a fila.
  - Recusa por decisão de outro coordenador (`DECISAO_CONCORRENTE` ou `PROTOCOLO_JA_FINALIZADO`): sem toast, a tela mostra o aviso `data-testid="aviso-decisao"` com a mensagem do servidor e o botão "Recarregar", e bloqueia Aprovar, Rejeitar e Cancelar. "Recarregar" busca o `split-screen` de novo e mostra o painel "Protocolo finalizado"; se a busca falhar, o aviso fica para nova tentativa. Os demais erros da decisão continuam com toast.
  - Em "Inferências do OCR", a linha "Nome no cadastro" fica logo abaixo de "Nome detectado". O nome detectado ganha destaque âmbar (com o `title` "Não confere com o nome do cadastro") quando `motivoRevisao` é `DIVERGENCIA_DADOS_ALUNO`, pelo `computed` `nomeDivergente`. A regra de nome **não** é repetida no front-end. Como o motivo é um só e segue a ordem dos gatilhos, uma divergência mascarada por `BAIXA_CONFIANCA_OCR` ou `CARGA_HORARIA_NAO_IDENTIFICADA` não recebe destaque; a comparação lado a lado continua visível.
  - Botão "Expandir" no quadro "Documento original", também nos protocolos já decididos: abre o `<app-visualizador-documento>` (`shared/components`), uma janela modal de ~95vw × 90vh em `z-40`, abaixo dos toasts. Ela fecha pelo botão "Fechar", pelo Esc ou por clique no fundo, prende o foco e o devolve ao botão ao fechar.
  - Como a presignedUrl expira em 300 s, cada abertura busca uma URL nova com `TriagemService.renovarUrlDocumento`, que chama o mesmo `GET .../split-screen` (só leitura: não gera log nem muda status) com `SILENCIAR_TOAST_ERRO`. Durante a busca, a janela mostra um indicador; em caso de erro, uma mensagem própria.
  - Só a janela usa a URL nova. O iframe da tela e o formulário (categoria, carga, justificativa e simulação) não são tocados.
  - Limitação: com o foco dentro do PDF (iframe de outra origem), o Esc não chega ao app.
- `alunos`: listagem paginada com nome, matrícula, curso, horas aprovadas × exigidas e situação, busca por nome ou matrícula, filtro por situação e botões "Extrato PDF" e "Extrato CSV" por linha.
  - Botão "Novo aluno" na barra de busca abre o `<app-cadastro-aluno-modal>` (`features/coordenacao/alunos`), em dois passos. Ele não fecha por Esc nem por clique no fundo, só pelos botões, prende o foco e o devolve ao fechar:
    1. formulário com nome, e-mail, matrícula e curso (dropdown com os cursos de `GET /api/coordenacao/cursos`, ordenados por nome num `computed`; sem cursos, link para `/coordenacao/cursos`). Validação no front espelhando a do back-end; os erros do servidor (400/422 com `errors`) aparecem no próprio campo, sem perder o que foi digitado. `AlunosCoordenacaoService.cadastrar` usa `SILENCIAR_TOAST_ERRO`;
    2. senha provisória no `<app-senha-provisoria>` (campo somente leitura, botão "Copiar" com `navigator.clipboard`; se falhar, a senha fica selecionada com a orientação de usar Ctrl+C; aviso de que ela não será exibida novamente e de que o aluno terá de trocá-la no próximo acesso). Ao fechar, a senha é descartada e a listagem é recarregada na página e com os filtros atuais.
  - Contas inativas mostram o badge "Inativa" ao lado do nome.
  - Cada linha termina com o botão "⋮" (`<app-menu-acoes>`, `shared/components/menu-acoes`), depois dos botões de extrato. O estado aberto fica no pai (`menuAbertoId`), então abrir o menu de outra linha fecha o anterior. Fecha por clique fora, Esc (devolvendo o foco ao botão), Tab, rolagem e ao escolher um item; abre com o foco no primeiro item e navega com setas, Home e End (`aria-haspopup`/`aria-expanded`/`aria-controls`). Usa posição fixa calculada a partir do botão, porque o contêiner da tabela tem `overflow-hidden`. Itens por estado da conta, vindos do `computed` `acoesPorAluno` (mapa por `aluno.id`, nunca método no template): conta ativa → "Redefinir senha" e "Inativar conta" (`ACOES_CONTA_ATIVA`); inativa → só "Reativar conta" (`ACOES_CONTA_INATIVA`).
  - "Redefinir senha" abre o `<app-redefinir-senha-modal>`: confirmação ("Gerar nova senha para <nome>? …") e depois a senha no mesmo `<app-senha-provisoria>` do cadastro. Mesmas regras do cadastro: só fecha pelos botões, prende o foco e o devolve, descarta a senha ao fechar; erros no próprio modal (`AlunosCoordenacaoService.redefinirSenha` com `SILENCIAR_TOAST_ERRO`). A listagem não é recarregada, porque nada nela muda.
  - "Inativar conta" e "Reativar conta" abrem o `<app-status-conta-modal>`: confirmação ("Inativar a conta de <nome>? O aluno perderá o acesso imediatamente. Os dados serão mantidos." ou "Reativar a conta de <nome>? O aluno voltará a entrar com a mesma senha."), com as mesmas regras de foco e de fechamento só pelos botões; erros no próprio modal (`AlunosCoordenacaoService.inativar/reativar` com `SILENCIAR_TOAST_ERRO`). Ao confirmar, só a linha do aluno é atualizada com o `ativo` da resposta, sem recarregar a página.
- `categorias`: CRUD com busca, filtros, modal e ativar/desativar. No modal, "Sem limite na categoria" desabilita o teto e envia `tetoHoras: null`.
- `cursos`: carga horária complementar exigida.

### Comum aos dois perfis
- Menu do usuário na `nav-bar`: o e-mail é um botão ("▾", `aria-haspopup`/`aria-expanded`) que abre um dropdown com "Ajustes" (`ajustesPath` vindo de cada layout); "Sair" fica fora do menu. Fecha com Esc (devolvendo o foco ao botão), com clique fora e ao escolher a opção. No portal do aluno, menu e sino nunca ficam abertos juntos: o sino é projetado no `ng-content`, e o `document:click` de cada um fecha o outro.
- `ajustes` (`/aluno/ajustes` e `/coordenacao/ajustes`, mesmo `AjustesComponent` em `features/shared`): troca da própria senha com senha atual, nova senha e confirmação.
  - Endpoint `PUT /api/usuarios/me/senha` (`UsuarioController` → `UsuarioService`), usuário identificado pelo token, corpo `AlterarSenhaRequest` com `senhaAtual` e `novaSenha` (a confirmação é só do front). Sucesso → **200** `TokenResponse` com um token novo e `Cache-Control: no-store` (até a etapa 5A era 204). A troca invalida as sessões anteriores, inclusive a que fez o pedido (ver Invalidação de sessões); o `UsuarioService` do front aplica o token devolvido com `AuthService.atualizarSessao`, então o usuário continua logado. A troca obrigatória, se pendente, é desligada. A troca é registrada no `log_usuario` (`SENHA_ALTERADA`), sem senha nem hash.
  - A senha atual é só `@NotBlank` e conferida com BCrypt, sem regra de formato, para senhas antigas fora do padrão. A nova senha tem de 8 a 72 caracteres, com letras e números (Bean Validation → 400 com `errors`), e no máximo 72 bytes em UTF-8 (limite do BCrypt → 422).
  - Senha atual incorreta ou nova igual à atual → **422**, nunca 401, porque o `errorInterceptor` encerraria a sessão. O login não tem validação de formato.
  - No front, `UsuarioService.alterarSenha` usa `SILENCIAR_TOAST_ERRO`: os erros aparecem no formulário (422 pelo `detail`, 400 pelos `errors`, demais com mensagem genérica). Sucesso → toast "Senha alterada com sucesso" e formulário limpo.

### Ainda não implementado
- **Confiança média da IA no painel da coordenação:** ficou de fora dos gráficos desta versão. Se for feita, deve ser uma média agregada de `documento.confianca_ocr` no mesmo endpoint.

---

## Diretrizes de implementação

### Back-end
- Camadas estritas: `controller → service → repository → domain/entity`.
- DTOs como Java Records. Nunca expor entidades JPA nos controllers.
- `@Valid` e Bean Validation (`jakarta.validation.*`) em todos os DTOs de entrada.
- Erros centralizados no `GlobalExceptionHandler` (`@RestControllerAdvice`) no padrão RFC 7807 (`ProblemDetail`). Exceções de negócio: `RegraNegocioException` (422), `RecursoNaoEncontradoException` (404), `DuplicidadeDocumentoException` (409), `DecisaoConcorrenteException` (409) e `DecisaoEmAndamentoException` (409).
- Lógica de cálculo só na Strategy e no `RegraCalculoService`. Integração com IA só via `TextractService`/`GeminiExtractionService`.
- Mudança de esquema = **nova** migração Flyway (`V13__...`). Nunca editar migrações já aplicadas.

### Front-end
- Standalone components, Signals/RxJS e Tailwind.
- Interfaces TypeScript em `core/models` espelhando exatamente os DTOs do Spring Boot.
- Rotas protegidas por `alunoGuard`/`coordenadorGuard` (e `/trocar-senha` pelo `trocaSenhaGuard`). O token é anexado pelo `authInterceptor`, e os erros são tratados pelo `errorInterceptor` + `NotificationService` (toasts). Expiração de sessão (timer do `exp` ou 401) só pelo `SessaoService`, iniciado no `AppComponent`. O container `<app-toast />` fica só no `AppComponent`, para os toasts aparecerem também nas telas de login. Erros de `/auth/login` não geram toast: o formulário mostra a mensagem inline. Não confundir com `NotificacoesAlunoService`, que cuida das notificações do RF14.
- Toast de erro: `SILENCIAR_TOAST_ERRO` cala todos os erros da requisição, e a tela passa a exibi-los. `CODIGOS_TRATADOS_PELA_TELA` cala só os `codigo`s listados e mantém os demais com toast (usado em `TriagemService.decidir`). Nos dois casos, 401 e o 403 de troca de senha seguem tratados pelo interceptor.
- Gráficos só pelo `<app-grafico>` (`shared/components/grafico`), que usa o Chart.js direto: registra apenas os controladores de barras e rosca, roda fora da zona do Angular, destrói o gráfico ao sair e lista os valores em `sr-only` para leitores de tela. **Não usar o ng2-charts**: a versão compatível com o Angular 17 (6.x) exige o `@angular/cdk` e o `lodash-es`. Cores em `shared/utils/cores-graficos.ts` e rótulos de eixo em `shared/utils/eixo.util.ts`.
- URL de iframe (`SafeResourceUrl`) sempre por `computed` derivado do signal da URL, nunca por método chamado no template: `bypassSecurityTrustResourceUrl` gera um objeto novo a cada detecção de mudanças, e o iframe recarrega a cada tecla (ou a cada polling do sino), passando a usar a presignedUrl vencida depois de 300 s. É o padrão do `documentoUrlSeguro` no split-screen e no histórico do aluno e do `urlExpandidaSegura`.
- Parâmetros de abertura de PDF: a URL do comprovante passa por `urlVisualizacaoDocumento(url, modo)` (`shared/utils/documento-url.util.ts`) dentro do mesmo `computed`, antes do `bypassSecurityTrustResourceUrl`.
  - Só PDF recebe o fragmento, identificado pela extensão no caminho da URL (a chave do S3 termina na extensão do arquivo original, em minúsculas). Imagens, string vazia e URL inválida voltam como vieram.
  - O fragmento não é enviado ao servidor; o resto da URL é mantido byte a byte, sem invalidar a assinatura da presignedUrl.
  - Modo `completo` (`#navpanes=0&view=FitH&pagemode=none&zoom=page-width`): sem painel lateral de miniaturas e ajustado à largura, com a barra de ferramentas do visualizador. Usado no Expandir e no "Ver comprovante" do aluno (modal de 768px, único lugar em que o aluno baixa ou imprime o arquivo).
  - Modo `compacto` (o mesmo, mais `toolbar=0`): também sem a barra de ferramentas. Usado no iframe da auditoria, cuja coluna (~476 a 540px) é mais estreita que a barra do visualizador do Chrome, que gerava rolagem horizontal. Zoom, download e impressão ficam no Expandir. Nunca usar `navpanes=1`: no Chrome, ele força a barra a aparecer mesmo com `toolbar=0`.
  - Chrome lê `navpanes`, `view` e `toolbar` e ignora `zoom=page-width` (só aceita número); o pdf.js do Firefox lê `pagemode` e `zoom` e ignora os demais. O Firefox não tem equivalente a `toolbar=0`: lá a barra continua no modo compacto, sem rolagem, porque ela se adapta à largura.
  - **Pendências de teste manual:** conferir o comportamento no Edge e se a barra do Chrome cabe nos 768px do "Ver comprovante" (se não couber, passar esse ponto para o modo compacto).
- Estilos globais de formulário em `styles.css` (sem o `@tailwindcss/forms`): `select` com fundo branco e seta própria em SVG (`appearance: none`; o seletor `select:not([multiple])` tem especificidade maior que o `px-3` para o espaço da seta prevalecer) e aparência de desabilitado; `input[type=number]` sem as setas nativas, mantendo o `type="number"`. Nos selects e inputs, borda, raio, fonte e foco (`focus:border-blue-500 focus:ring-1 focus:ring-blue-500`) continuam nas classes do Tailwind de cada campo.
- A rolagem do mouse não altera campo numérico: o `BloqueioRolagemCampoNumericoService`, iniciado no `AppComponent`, tem um listener passivo de `wheel` no `document` que tira o foco do `input[type=number]` focado antes de o navegador aplicar o passo. A página continua rolando, e as setas do teclado continuam funcionando. Vale para qualquer campo numérico novo, sem diretiva.

### Testes
- Back-end: JUnit 5, Mockito, AssertJ, Spring Boot Test (MockMvc) e Spring Security Test. Suíte atual sem os LiveTests (`./mvnw test -Dtest='!*LiveTest'`): 546 testes, todos passando. A suíte precisa do PostgreSQL do `docker-compose.yml` rodando.
- **Conexões na suíte:** o cache de testes mantém abertos os contextos Spring (11 hoje), cada um com seu pool, e o PostgreSQL aceita 100 conexões. O `application-test.yml` usa `hikari.minimum-idle: 1` para os contextos parados não segurarem 10 conexões ociosas cada; sem isso, a suíte falha com `FATAL: sorry, too many clients already`. Considere esse custo ao criar uma nova combinação de `@MockitoBean`/`@MockitoSpyBean`, que gera um contexto novo.
- **Banco exclusivo de testes:** a suíte usa `atividades_complementares_test`, no mesmo container, host, porta e usuário do banco de desenvolvimento, que nunca é tocado pelos testes. O nome vem de `TEST_DB_NAME` (variável própria, para um `DB_NAME` exportado não levar os testes ao banco de dev); `DB_HOST`, `DB_PORT`, `DB_USERNAME` e `DB_PASSWORD` valem para os dois.
  - As classes usam `@ActiveProfiles({"dev", "test"})`: o último perfil prevalece, então o datasource do `application-test.yml` sobrescreve o do dev. Manter o `test` por último.
  - Ambiente novo (volume vazio): o `docker-compose.yml` monta `docker/postgres/init` em `/docker-entrypoint-initdb.d`, e o `01-criar-banco-de-testes.sql` cria o banco. Volume já existente (o init não roda de novo): criar uma vez com `docker exec atividades-complementares-db psql -U atividades_user -d postgres -c "CREATE DATABASE atividades_complementares_test"`. O Flyway aplica as migrações no banco de testes na primeira execução.
  - **Trava:** o `BancoDeTestesGuard` (`EnvironmentPostProcessor` só do código de teste, registrado em `src/test/resources/META-INF/spring.factories`) lê `spring.datasource.url` antes de criar o DataSource e de rodar o Flyway e derruba o contexto com `IllegalStateException` se o nome do banco não terminar em `_test`. Não fica no classpath da aplicação, então dev e prod não mudam.
  - Testes não podem depender de dados do banco de dev: o banco de testes só tem o que as migrações e os próprios testes criam.
- Concorrência (`DecisaoConcorrenteIntegrationTest`): sem `@Transactional` na classe, com duas threads presas numa `CyclicBarrier` no spy de `usuarioRepository.findByEmail`, para as duas passarem pela checagem de status antes de uma gravar. Em spy de repositório do Spring Data, `callRealMethod()` não funciona: use a resposta padrão do spy (`mockingDetails(...).getMockCreationSettings().getDefaultAnswer()`), que delega ao repositório real.
- Saldo concorrente (`SaldoAlunoConcorrenteIntegrationTest`): usa a mesma barreira e, depois de `somarHorasAprovadasPorAluno`, uma pausa limitada no spy, que só existe no código de teste. Sem o lock, as duas aprovações leem o mesmo saldo; com ele, a primeira esgota a pausa e confirma antes de a segunda ler. Por isso, o mesmo teste falha sem a correção (20 h com limite de 10 h) e passa com ela. Não usar barreira depois da leitura do saldo: com o lock, ela nunca seria alcançada pelas duas threads.
- Testes `*LiveTest` chamam AWS/Gemini reais e só rodam com credenciais (`@EnabledIfEnvironmentVariable(named = "GEMINI_API_KEY")`). Não remover essa condição.
- Fixtures de certificados reais em `src/test/resources/fixtures`.
- Front-end: Jasmine/Karma (`npx ng test --watch=false --browsers=ChromeHeadless`). Suíte atual: 387 testes, todos passando.
- Todo endpoint ou regra de cálculo novo deve vir com testes unitários e, quando houver endpoint, teste de integração.

### Protocolo de trabalho
1. Não alterar assinaturas de métodos ou contratos de API existentes sem confirmação prévia.
2. Ao criar novos endpoints ou regras de cálculo, incluir os testes correspondentes.
3. Manter o código limpo, sem comentários desnecessários ou código morto.
4. Ao concluir uma funcionalidade, atualizar a seção "Ainda não implementado" deste arquivo.
