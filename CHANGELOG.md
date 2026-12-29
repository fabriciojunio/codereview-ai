# Changelog

Todas as mudanças notáveis neste projeto serão documentadas neste arquivo.

O formato segue [Keep a Changelog](https://keepachangelog.com/pt-BR/1.0.0/),
e este projeto adere ao [Versionamento Semântico](https://semver.org/lang/pt-BR/).

## [Não Lançado]

### Segurança (28/12/2026)
- Spring Boot 4.1.4, que fecha duas falhas críticas (Tomcat embutido e
  `spring-boot-security`) e uma média no `spring-security-web`
- Token de acesso emitido e conferido pelo `nimbus-jose-jwt` no lugar do jjwt,
  que tem uma falha de descompressão sem correção publicada (GHSA-j78m). Só
  HS256 é aceito; token sem assinatura, cifrado, sem dono ou sem validade é
  recusado. Quem estiver com sessão aberta entra de novo uma vez
- A chave de desenvolvimento local passa a ser Base64 válido: a antiga impedia
  o perfil `dev` de subir

### Segurança (30/10/2026)
- Spring Boot 3.3.13 para 4.1.2. A linha 3.x parou de receber correção em
  junho de 2026 e o Dependency-Check acusava dezenas de CVEs no Spring, no
  Netty e no Tomcat. Pelo caminho: starters em módulo (Flyway, cache, tracing,
  teste de MVC e de segurança), Jackson 3 no código inteiro, `@MockitoBean` no
  lugar de `@MockBean`, springdoc 3.1.1 e okhttp de teste alinhado ao do
  OpenTelemetry
- amqp-client 5.37.0 e OpenTelemetry 1.67.0 acima do que o Boot gerencia, para
  fechar três altas do cliente do RabbitMQ e uma do OpenTelemetry. OSV sem achado
- `@EnableCaching` sai da classe principal para o `RedisConfig`, e o mapeador do
  cache deixa de ser bean: ele tomava o lugar do mapeador da aplicação
- O 401 do `RestAuthenticationEntryPoint` ganhou teste do formato RFC 7807
- Dependency-Check 13.0.0, que lê a base atual da NVD sem estourar campo

### Adicionado
- Suporte a análise de código TypeScript via prompt especializado
- Endpoint de métricas para monitoramento de análises realizadas
- Tabela de métricas no banco de dados para histórico de uso
- Gate de cobertura no build com JaCoCo: 70% de instruções e 60% de ramos.
  Abaixo disso o build reprova, então a cobertura não regride sem alguém
  decidir baixar o mínimo de propósito
- Job dedicado na CI para o teste de fluxo completo com Testcontainers. Antes
  ele estava excluído do gate e não rodava em lugar nenhum
- Resumo de cobertura no sumário da execução da CI
- 75 testes novos, concentrados na camada de segurança e nas regras de
  negócio: emissão e validação de token, filtro de autenticação, cadastro e
  login, cache, tradução de erro para HTTP, cota por hora, limite de linhas,
  dono do ticket e validação de URL do GitHub

### Corrigido
- Revisão inexistente e revisão de outro usuário respondiam **400**, quando o
  correto é **404**. A `ReviewNotFoundException` existia no projeto mas nunca
  era lançada, e o caso caía na regra genérica de argumento inválido. Os dois
  casos continuam respondendo igual de propósito, para não revelar que um
  ticket existe para quem não é dono dele

### Segurança
- Passou a existir teste cobrindo que token adulterado, assinado com outra
  chave ou expirado é recusado, e que nenhum desses caminhos popula o contexto
  de segurança
- Passou a existir teste cobrindo que a resposta de erro genérica não vaza
  mensagem interna de exceção, e que falha de autenticação não revela qual
  usuário foi tentado

## [1.0.0] - 2026-04-11

### Adicionado
- Análise de código via LLM local (Ollama) com modelos Mistral e CodeLlama
- Fila assíncrona com RabbitMQ para processamento de revisões
- Cache de resultados com Redis (TTL configurável)
- Autenticação JWT com registro e login de usuários
- Streaming SSE para entrega de resultados em tempo real
- Suporte inicial a Java, Python e JavaScript
- Integração com GitHub para busca de código de PRs
- Schema inicial do banco PostgreSQL com Flyway
- Configuração Docker Compose completa (Ollama, RabbitMQ, Redis, PostgreSQL)
- Documentação OpenAPI/Swagger disponível em `/swagger-ui.html`
- Prompts especializados por linguagem para maior qualidade de análise
