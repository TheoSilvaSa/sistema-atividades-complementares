# Sistema de Gestão e Validação de Atividades Complementares com Inteligência Artificial

Plataforma web que automatiza a leitura, a triagem e a pré-validação de certificados de atividades complementares. O aluno envia o certificado, um *pipeline* de IA (Amazon Textract + Google Gemini) extrai nome, carga horária e data, um motor de regras calcula as horas pela tabela oficial da instituição e a coordenação decide numa tela de auditoria lado a lado (*Human-in-the-Loop*).

Trabalho de Conclusão de Curso de Engenharia de Software da **Faculdade SENAI Fatesg** (2026).

- **Autores:** Théo da Silva Sá e João Vitor Bier Barros
- **Orientador:** Prof. Gustavo Vinhal

## Funcionalidades

**Aluno**
- Envio de certificados (PDF, PNG ou JPEG, até 5 MB) com análise por IA.
- Painel de horas por eixo e por categoria, com o saldo restante de cada uma.
- Histórico com o status de cada envio e acesso ao próprio arquivo.
- Notificações de aprovação, rejeição e revisão.
- Extrato em PDF ou CSV.

**Coordenação**
- Painel gerencial com a situação dos certificados e dos alunos e o desempenho da IA.
- Triagem em fluxo regular, fila de exceções e histórico.
- Auditoria lado a lado: documento original, campos extraídos com a confiança de cada um, simulação do recálculo e decisão (aprovar, rejeitar ou cancelar).
- Cadastro de alunos com senha provisória, redefinição de senha e inativação de conta.
- Configuração das categorias (percentual ou horas fixas, piso, teto) e da carga horária exigida por curso.
- Trilha de auditoria das decisões e das ações sobre contas.

## Arquitetura e tecnologias

| Camada | Tecnologias |
| --- | --- |
| Front-end | Angular 17, TypeScript, Tailwind CSS, Chart.js |
| Back-end | Java 21, Spring Boot 3.5 (Web, Data JPA, Security, Validation), JWT |
| Banco de dados | PostgreSQL 16, com o esquema versionado pelo Flyway |
| Arquivos | Amazon S3 (bucket privado, acesso por URL pré-assinada) |
| Extração | Amazon Textract (OCR) e Google Gemini (LLM), com modelo reserva e fila de exceções |
| Testes | JUnit 5, Mockito e Spring Boot Test no back-end; Jasmine e Karma no front-end |

O back-end é organizado em camadas (controller, service, repository). O motor de regras usa o padrão *Strategy*, e as integrações com a nuvem ficam isoladas em serviços próprios.

## Estrutura do repositório

```
backend/            API Spring Boot (código, migrações Flyway e testes)
frontend/           Aplicação Angular
docker/             Script de inicialização do PostgreSQL (cria o banco de testes)
docker-compose.yml  PostgreSQL para desenvolvimento e testes
```

## Como executar localmente

### Pré-requisitos

- Java 21
- Node.js 18 ou superior e npm
- Docker
- Uma conta AWS com um bucket S3 e permissão de uso do Textract
- Uma chave de API do Google Gemini

### 1. Banco de dados

```bash
docker compose up -d
```

Sobe o PostgreSQL na porta 5432 com o banco de desenvolvimento e o de testes.

### 2. Variáveis de ambiente

O perfil `dev` é o padrão e já tem valores de desenvolvimento para o banco e para o JWT. Para a extração funcionar, defina:

| Variável | Descrição |
| --- | --- |
| `GEMINI_API_KEY` | Chave da API do Google Gemini |
| `S3_BUCKET_NAME` | Nome do bucket S3 |
| `AWS_REGION` | Região da AWS (padrão `us-east-1`) |
| `AWS_ACCESS_KEY_ID` e `AWS_SECRET_ACCESS_KEY` | Credenciais da AWS (ou um perfil configurado em `~/.aws`) |

Opcionais: `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET` (obrigatória fora do perfil `dev`, com pelo menos 32 caracteres), `GEMINI_MODEL`, `GEMINI_FALLBACK_MODEL` e `CORS_ALLOWED_ORIGINS`.

Nunca versione as credenciais: o `.gitignore` já ignora arquivos `.env`.

### 3. Back-end

```bash
cd backend
./mvnw spring-boot:run
```

No Windows, use `mvnw.cmd spring-boot:run`. A API sobe em `http://localhost:8080`, e o Flyway cria as tabelas e carrega as categorias da tabela oficial na primeira execução.

### 4. Front-end

```bash
cd frontend
npm install
npm start
```

A aplicação abre em `http://localhost:4200`.

### 5. Primeiro coordenador

Não há autocadastro. Os alunos são cadastrados pela coordenação, mas o primeiro coordenador é criado direto no banco:

1. Gere o hash BCrypt da senha (com letras e números, mínimo de 8 caracteres):

   ```bash
   docker run --rm httpd:2.4-alpine htpasswd -bnBC 10 "" 'SuaSenha123' | tr -d ':\n'
   ```

2. Abra o banco:

   ```bash
   docker exec -it atividades-complementares-db psql -U atividades_user -d atividades_complementares
   ```

3. Insira o coordenador, com o e-mail em minúsculas e o hash gerado no passo 1:

   ```sql
   INSERT INTO usuario (nome, email, senha_hash, role)
   VALUES ('Coordenação', 'coordenacao@exemplo.edu.br', '<hash>', 'ROLE_COORDENADOR');
   ```

Depois, entre pelo login da coordenação, cadastre o curso com a carga horária exigida e, em seguida, os alunos.

## Testes

```bash
# Back-end (precisa do PostgreSQL do docker-compose rodando)
cd backend
./mvnw test -Dtest='!*LiveTest'

# Front-end
cd frontend
npx ng test --watch=false --browsers=ChromeHeadless
```

Os testes do back-end usam um banco exclusivo (`atividades_complementares_test`) e nunca tocam o banco de desenvolvimento. Os testes `*LiveTest` chamam a AWS e o Gemini de verdade e só rodam quando `GEMINI_API_KEY` está definida.
