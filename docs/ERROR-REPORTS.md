# Relatórios voluntários de erro

## Fluxo e conteúdo

Disponível nos dois loaders, nas configurações (clássicas ou compartilhadas) ou via `/spotify report`, mesmo sem login Spotify. Erros selecionados de login, reprodução, consultas, configuração, operações do serviço e salas registram um evento técnico. O aviso genérico é reservado a falhas terminais de conexão/reprodução, configuração e incompatibilidades graves não tratadas pela interface. Tentativas recuperáveis, consultas, falhas de fundo e indisponibilidade de áudio de sala permanecem no relatório sem duplicar o feedback específico da interface. Avisos dentro do intervalo de 60 segundos são descartados, não agendados para aparecer depois. O aviso não envia nada. O mod não captura todo erro de Minecraft/outros mods e não pode enviar após um encerramento fatal da JVM.

A tela exige relato não vazio, revisão da cópia sanitizada e confirmação separada. O intervalo mínimo de 30 segundos não agenda transmissões; cada envio continua exigindo confirmação. Editar/cancelar antes da confirmação não transmite dados. A prévia pode ser rolada por mouse ou teclado (Tab, setas, Home/End). Um envio já confirmado não pode ser desfeito fechando a tela.

| Dados enviados | Observação |
|---|---|
| Nome Minecraft | Nome de até 16 caracteres, não UUID |
| Premium | Sim, não ou não verificado; informação do cliente, sem prova de identidade |
| Versão | Loader/Minecraft e versão do mod |
| Relato | Até 700 caracteres Unicode; filtragem de conteúdo potencialmente sensível |
| Diagnóstico | Até 16 eventos em RAM, timestamp UTC, categoria, tipo da exceção e até quatro frames do próprio mod |
| latest.log (opcional, marcado inicialmente) | Trecho das últimas linhas do log ativo da instância, limitado a 96 KiB e 1.200 linhas após filtragem |

O cliente lê apenas `logs/latest.log` na instância atual, em uma thread de fundo, até 192 KiB do final do arquivo. Não lê arquivos comprimidos, outros logs, credenciais, pastas de outros perfis ou links simbólicos. Tenta omitir linhas que pareçam conter chat, tokens, senhas, PINs, credenciais e dados de conexão; filtra URLs, e-mails, IPs, UUIDs, caminhos comuns e alguns tokens. Mantém timestamps, mensagens técnicas e stack traces quando não contêm padrões sensíveis. A filtragem é heurística: dados de outros mods e informações pessoais ainda podem aparecer. **Revise a prévia inteira e desmarque a opção de log se não quiser compartilhá-lo.** O relatório não é enviado antes da confirmação. O servidor normaliza o trecho novamente; versões antigas continuam compatíveis sem o campo de log.

Um evento `LOGIN` sem tipo de exceção indica uma tentativa em andamento, não uma falha; ele não dispara aviso de erro. Falhas reais, inclusive erros de ligação de bibliotecas Java, registram o tipo técnico sem o texto da exceção.

O coordenador recebe a requisição HTTPS; o Discord recebe um embed verde com título, jogador, Premium, versão, relato, quantidade de eventos, timestamp e os anexos `diagnostico.txt` e, quando autorizado e disponível, `latest.log` (trecho filtrado, não o arquivo integral). Menções são desativadas e formatação do usuário é escapada. Só disponibilize o canal a pessoas autorizadas; defina uma política de retenção e remova relatórios após resolver o problema. Não há banco de dados de relatórios no coordenador. O provedor de hospedagem pode registrar metadados de conexão conforme suas próprias políticas.

## Configuração do responsável (Render)

1. Crie um webhook exclusivo no canal privado de suporte. Revogue qualquer webhook que tenha sido exposto fora do gerenciador de segredos.
2. No serviço do coordenador de salas, configure a variável de ambiente secreta **SPOTIFY_ERROR_REPORT_WEBHOOK** com a URL HTTPS completa do novo webhook. Nunca coloque o valor no código, arquivos de configuração dos clientes, PRs, logs ou artefatos.
3. Após merge aprovado, implante o coordenador atualizado com `Dockerfile.coordinator`. Preserve `PORT`, `SPOTIFY_ROOM_PUBLIC=true`, HTTPS na borda e o volume de banimentos (se configurado); o processo deve ser único enquanto as salas estão em memória.
4. Confirme que `/healthz` segue disponível e faça um envio manual de teste do jogo com relato sintético e confirmação explícita. Verifique embed/anexo no canal correto, ausência de menções e mensagem de sucesso no jogo.

Sem segredo válido, o endpoint responde 503 e o restante do coordenador continua funcionando. Os JARs contêm somente a URL pública HTTPS do coordenador, nunca a credencial Discord. O caminho do encaminhamento aceita somente o host Discord e formato de webhook previstos; não segue redirecionamentos. O segredo fica no processo servidor.

## Contrato operacional

- Após a confirmação, o cliente solicita um desafio em `GET /v1/report/challenge` com o hash do corpo, calcula uma prova de trabalho SHA-256 de custo limitado em uma thread de fundo e envia `POST /v1/report`, JSON versão 1, até 640 KiB (log limitado separadamente a 96 KiB), tamanho declarado obrigatório; sem query.
- O desafio é assinado com chave aleatória exclusiva do processo servidor, vinculado aos bytes exatos do relatório, expira em 90 segundos e não pode autorizar uma segunda entrega. Clientes antigos sem desafio são rejeitados. Não exige configuração adicional no Render.
- O HttpServer encerra requisições incompletas com prazo de 5 segundos (verificação a cada segundo); duas leituras em andamento no máximo, separadas do único encaminhamento ao Discord. O encaminhamento só começa após leitura, hash, prova e validação do conteúdo.
- Normalização e validação novamente no servidor. Entrega em uma única operação concorrente, sem fila ilimitada.
- No cliente, uma requisição por vez e intervalo mínimo de 30 segundos entre tentativas; sem reenvio automático.
- No servidor, intervalo mínimo de 30 segundos e até 3 tentativas por endereço de conexão direta em 10 minutos, 12 globais em 10 minutos e 60 globais em 24 horas. Limites em memória, reiniciados com o processo. Não confia em cabeçalhos de IP fornecidos pelo cliente; atrás de proxy, vários jogadores podem compartilhar os mesmos limites, inclusive o intervalo de 30 segundos.
- Respostas: 204 quando Discord aceita, 400 inválido, 403 desafio ausente/inválido/expirado/reutilizado, 405 método/caminho, 411 tamanho ausente, 413 acima do limite, 415 tipo inválido, 429 limite/ocupado, 502 falha de encaminhamento, 503 desativado.
- Tempos de espera limitados na rede; falha/timeout ambíguo não gera retry automático. Evite repetir imediatamente.
- O endpoint é público: um JAR distribuído não pode provar que a requisição veio do código oficial. Um programa externo pode implementar o protocolo de desafio; assinatura, prova de trabalho, bloqueio de repetição e cotas dificultam abuso sem distribuir um segredo, mas não substituem autenticação de identidade, não impedem todo ataque distribuído nem esgotamento da cota. Nome e Premium não são evidência confiável. A defesa de borda da hospedagem continua necessária contra saturação de conexões. Monitore o serviço e desabilite/rotacione o webhook em incidente.

## Testes

`scripts/check-core.sh`: sanitização do relato e do log, leitura limitada, ausência de arquivo, links simbólicos, diagnóstico, notificação e limites. JUnit `ReportEndpointTest`: servidor HTTP local com destino simulado (não envia a Discord), códigos de resposta, embed e anexo latest.log, bloqueio de menções, desafio falsificado/expirado/reutilizado, corpo adulterado, intervalo e socket com corpo incompleto enquanto outro relatório é entregue. `scripts/check-ui-core.sh`: consentimento, edição/cancelamento, envio único e navegação por teclado em 320×240. A verificação de JARs e as fixtures reais cobrem a presença/abertura da tela nos dois loaders; a prova e o intervalo também fazem parte do probe do JAR legado em Java 8.

A entrega real e a aparência no canal precisam de um teste do proprietário após merge, configuração e deploy do servidor com o novo protocolo, usando JAR igualmente atualizado. Não use o webhook real em testes automatizados.
