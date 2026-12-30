# Relatórios voluntários de erro

## Fluxo e conteúdo

Disponível nos dois loaders, nas configurações (clássicas ou compartilhadas) ou via `/spotify report`, mesmo sem login Spotify. Erros selecionados de login, reprodução, consultas, configuração, operações do serviço, conexão das salas e falhas terminais do áudio local registram um evento técnico e podem gerar um aviso no jogo. O aviso é limitado e não envia nada. O mod não captura todo erro de Minecraft/outros mods e não pode enviar após um encerramento fatal da JVM.

A tela exige relato não vazio, revisão da cópia sanitizada e confirmação separada. Editar/cancelar antes da confirmação não transmite dados. A prévia pode ser rolada por mouse ou teclado (Tab, setas, Home/End). Um envio já confirmado não pode ser desfeito fechando a tela.

| Dados enviados | Observação |
|---|---|
| Nome Minecraft | Nome de até 16 caracteres, não UUID |
| Premium | Sim, não ou não verificado; informação do cliente, sem prova de identidade |
| Versão | Loader/Minecraft e versão do mod |
| Relato | Até 700 caracteres Unicode; filtragem de conteúdo potencialmente sensível |
| Diagnóstico | Até 16 eventos em RAM, timestamp UTC, categoria, tipo da exceção e até quatro frames do próprio mod |

Não são coletados arquivos de log completos, mensagens de exceção, chat, nome da conta Spotify, senha, PIN, credenciais, histórico de músicas, conteúdo de áudio ou caminhos de sistema do stack trace. O texto livre passa por filtros de URLs, tokens, e-mails, IPs, UUIDs e caminhos comuns no cliente e servidor. Isso não garante detectar qualquer informação pessoal; revise a prévia e não digite segredos.

O coordenador recebe a requisição HTTPS; o Discord recebe um embed verde com título, jogador, Premium, versão, relato, quantidade de eventos, timestamp e o anexo `diagnostico.txt`. Menções são desativadas e formatação do usuário é escapada. Só disponibilize o canal a pessoas autorizadas; defina uma política de retenção e remova relatórios após resolver o problema. Não há banco de dados de relatórios no coordenador. O provedor de hospedagem pode registrar metadados de conexão conforme suas próprias políticas.

## Configuração do responsável (Render)

1. Crie um webhook exclusivo no canal privado de suporte. Revogue qualquer webhook que tenha sido exposto fora do gerenciador de segredos.
2. No serviço do coordenador de salas, configure a variável de ambiente secreta **SPOTIFY_ERROR_REPORT_WEBHOOK** com a URL HTTPS completa do novo webhook. Nunca coloque o valor no código, arquivos de configuração dos clientes, PRs, logs ou artefatos.
3. Após merge aprovado, implante o coordenador atualizado com `Dockerfile.coordinator`. Preserve `PORT`, `SPOTIFY_ROOM_PUBLIC=true`, HTTPS na borda e o volume de banimentos (se configurado); o processo deve ser único enquanto as salas estão em memória.
4. Confirme que `/healthz` segue disponível e faça um envio manual de teste do jogo com relato sintético e confirmação explícita. Verifique embed/anexo no canal correto, ausência de menções e mensagem de sucesso no jogo.

Sem segredo válido, o endpoint responde 503 e o restante do coordenador continua funcionando. Os JARs contêm somente a URL pública HTTPS do coordenador, nunca a credencial Discord. O caminho do encaminhamento aceita somente o host Discord e formato de webhook previstos; não segue redirecionamentos. O segredo fica no processo servidor.

## Contrato operacional

- `POST /v1/report`, JSON versão 1, até 32 KiB, tamanho declarado obrigatório; sem parâmetros de query.
- Normalização e validação novamente no servidor. Entrega em uma única operação concorrente, sem fila ilimitada.
- No cliente, uma requisição por vez e intervalo mínimo de 60 segundos entre tentativas; sem reenvio automático.
- No servidor, até 3 tentativas por endereço de conexão direta em 10 minutos, 12 globais em 10 minutos e 60 globais em 24 horas. Limites em memória, reiniciados com o processo. Não confia em cabeçalhos de IP fornecidos pelo cliente; atrás de proxy, vários jogadores podem compartilhar limite.
- Respostas: 204 quando Discord aceita, 400 inválido, 405 método/caminho, 411 tamanho ausente, 413 acima do limite, 415 tipo inválido, 429 limite/ocupado, 502 falha de encaminhamento, 503 desativado.
- Tempos de espera limitados na rede; falha/timeout ambíguo não gera retry automático. Evite repetir imediatamente.
- O endpoint é público, sem autenticação forte; nome e Premium não são evidência confiável. As cotas mitigam spam, mas não impedem todos os ataques distribuídos ou esgotamento de cota. Monitore o serviço e desabilite/rotacione o webhook em incidente.

## Testes

`scripts/check-core.sh`: sanitização, diagnóstico, notificação e limites. JUnit `ReportEndpointTest`: servidor HTTP local com destino simulado (não envia a Discord), códigos de resposta, embed e bloqueio de menções. `scripts/check-ui-core.sh`: consentimento, edição/cancelamento, envio único e navegação por teclado em 320×240. A verificação de JARs e as fixtures reais cobrem a presença/abertura da tela nos dois loaders.

A entrega real e a aparência no canal precisam de um teste do proprietário após configuração e deploy. Não use o webhook real em testes automatizados.
