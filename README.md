# Spotify Mod

Player Spotify integrado ao Minecraft, com miniplayer personalizável, letras sincronizadas, biblioteca, busca e salas de música. Usa a conta do próprio jogador e um cliente Spotify Connect não oficial ([librespot-java](https://github.com/librespot-org/librespot-java)). Não é afiliado ao Spotify, à Mojang ou à Microsoft.

## Instalação e compatibilidade

| Minecraft | Loader | Java para jogar | Estado |
|---|---|---|---|
| 1.21.11 | Fabric + Fabric API para esta versão | 21 | Alvo principal |
| 1.8.9 | Forge 11.15.1.2318 (sem Fabric API) | 8 atualizado | Prévia de compatibilidade |

Use o JAR correspondente ao seu Minecraft/loader. Outras versões ainda não são certificadas. A reprodução direta via Spotify Connect requer Premium; não há garantia de áudio para todas as faixas em salas com convidados sem Premium. Consulte [fontes autorizadas](docs/ROOM-AUTHORIZED-AUDIO.md).

1. Coloque o JAR do alvo correto em `mods/` do perfil de jogo.
2. Abra um mundo, pressione **O** ou execute `/spotify ui`.
3. Use `/spotify login`, autorize no navegador e retorne ao jogo. A sessão pode reconectar automaticamente nos próximos mundos.
4. Use **F7** para salas de música, ou **M** para alternar o miniplayer.

## Atalhos e comandos

Todos os 11 atalhos são configuráveis nas configurações do mod e nos controles do Minecraft.

| Tecla padrão | Ação |
|---|---|
| O | Abrir/fechar player |
| M | Alternar miniplayer |
| Enter numérico | Posicionar HUD |
| 6 numérico | Próxima faixa |
| 4 numérico | Reiniciar faixa; dois toques em até 400 ms voltam à anterior |
| 5 numérico | Pausar/retomar |
| 8 numérico | Alternar reprodução aleatória |
| + / − numéricos | Volume ±5 pontos percentuais (aliases = / −) |
| Decimal numérico | Alternar letras/volume (alias .) |
| F7 | Abrir salas |

Os aliases de pontuação só se aplicam aos atalhos originais; a tecla personalizada tem precedência. A digitação em campos não deve acionar atalhos de transporte.

Comandos de uso comum:

```text
/spotify ui
/spotify login
/spotify play spotify:track:<id>
/spotify pause
/spotify resume
/spotify next
/spotify previous
/spotify volume <0-100>
/spotify settings
/spotify hud
/spotify report
/spotify updates
```

## Interface e preferências

- Player com pesquisa, biblioteca, playlists, fila, controle de volume, progresso e letras. A seleção e a navegação são mantidas durante o mundo e descartadas ao sair.
- HUD de posição unificada, quatro formatos predefinidos (Compacto, Faixa, Card e Simples), tamanhos e formatos personalizados, edição por elemento, perfis, cores HEX/RGB e importação/exportação de aparência em JSON.
- O HUD respeita F1; os overlays dos menus e chat usam a mesma âncora. Controle de áudio e renderização têm recursos limitados e caches temporários, com limpeza ao desconectar.
- Preferências e credenciais ficam em `config/spotify-mod/`. Não compartilhe a pasta nem o arquivo de credenciais; exporte apenas perfis de aparência. Nome do dispositivo e qualidade de áudio se aplicam na próxima conexão.
- As salas usam a UI compartilhada por padrão, com a fonte, os botões nativos, o fundo do jogo e os campos de texto no estilo do player clássico. Quando o player compartilhado é ativado, as salas adotam o mesmo tema moderno; `-Dspotify.ui.classicRooms=true` restaura as telas clássicas. O player, configurações, editor HUD, atalhos e autorização compartilhados permanecem opt-in via `-Dspotify.ui.sharedPlayer=true`. Consulte o [progresso da UI](docs/ui/README.md). Paridade visual e desempenho em hardware real ainda precisam de aceitação.

## Salas de música

Abra **F7** para descobrir salas, criar uma sala ou entrar em uma existente. O host controla reprodução, permissões, fila e participantes; o suporte a PIN, amigos e convites depende das opções da sala. O coordenador HTTPS integrado permite compartilhar estado sem instalar o mod no servidor; o Fabric também possui transporte nativo quando o servidor o suporta. O Forge usa o coordenador.

O protocolo de salas é v6: mantenha clientes e coordenador compatíveis. O serviço gratuito pode demorar a acordar; reinícios encerram salas em memória. O coordenador recebe identidade aleatória por instalação, nome de jogador e dados da sala; nunca recebe tokens Spotify ou áudio.

A sincronização compartilha metadados e estado, não garante que todos os ouvintes tenham acesso ao áudio. Cada cliente precisa de uma fonte autorizada; não é necessário compartilhar credenciais. Não use o mod para contornar restrições de acesso ou direitos de terceiros.

O cliente depende de APIs não oficiais que podem mudar ou ficar indisponíveis. Use por sua própria conta e risco, observando os termos aplicáveis.

## Atualizações do mod

As duas versões verificam periodicamente um catálogo público de versões do projeto, sem login Spotify e sem bloquear o jogo. Quando há uma versão mais recente compatível, aparece um aviso; abra **Verificar atualizações** nas configurações ou use `/spotify updates`. Os links oficiais de Modrinth, CurseForge e GitHub aparecem apenas quando cadastrados para uma publicação real. Nenhum JAR é baixado ou instalado pelo mod. O catálogo oficial permanece desativado enquanto não houver publicações; o catálogo de previews acompanha os builds de teste no GitHub Actions. A partir da versão 0.1.1, a tela inclui o botão **Testar aviso** (simulação local) para conferir a notificação mesmo sem uma versão mais recente. Veja [distribuição e notificações](docs/multiversion.md#notificações-de-novas-versões).

## Reportar um problema

Nas configurações, escolha **Reportar erro**, ou use `/spotify report`. Em algumas falhas do mod aparece um aviso sugerindo o comando; ele não abre a tela nem transmite dados sozinho.

1. Descreva o ocorrido e como reproduzir.
2. Escolha **Revisar relatório**. Confira nome Minecraft, versão, estado Premium (ou não verificado), seu relato e até 16 eventos técnicos recentes do mod e, se marcado, o trecho recente do arquivo `logs/latest.log`, filtrado antes da confirmação. Use a roda do mouse ou Tab/setas para ler a prévia.
3. Escolha **Confirmar envio** somente se concordar com a transmissão ao Discord da equipe. Você também pode voltar, editar ou cancelar.

O relatório pode incluir o trecho filtrado de `latest.log` após revisão e confirmação; não inclui o arquivo integral, e procura omitir chat, credenciais e outros dados sensíveis. Os eventos estruturados não incluem mensagens brutas de exceções. Há filtragem de provável informação sensível, mas evite inserir dados pessoais manualmente. O intervalo mínimo entre envios é de 30 segundos, sempre mediante confirmação. O servidor exige um desafio criptográfico temporário por relatório; a defesa reduz abuso, mas não garante exclusividade de clientes públicos. O webhook permanece exclusivamente no servidor; o envio exige que o coordenador esteja atualizado e configurado. Consulte [privacidade, limites e configuração](docs/ERROR-REPORTS.md).

## Compilação e testes

Na raiz, use JDK 25+ para executar Gradle/Fabric (o mod é destinado ao Java 21):

```bash
./gradlew clean build
./gradlew runClient
./gradlew runClientGameTest
```

Para Forge, use JDK 17 para Gradle e tenha Java 8 instalado para a verificação do JAR:

```bash
bash versions/forge-1.8.9/gradlew -p versions/forge-1.8.9 clean build
bash versions/forge-1.8.9/gradlew -p versions/forge-1.8.9 -PlegacySmoke legacyClientSmoke
```

Os JARs são produzidos em `build/libs/` e `versions/forge-1.8.9/build/libs/`. Use o artefato remapeado, não um JAR de fontes/dev. Consulte [multi-versão](docs/multiversion.md) para etapas de distribuição e pré-requisitos.

```bash
bash scripts/check-core.sh
bash scripts/check-ui-core.sh
python scripts/test-prepare-distribution.py
python scripts/test-ui-evidence.py
```

O CI executa builds, verificações de arquivos/bytecode, testes e fixtures gráficas. Testes offline não comprovam reprodução real, desempenho em hardware nem entrega real de relatórios ao Discord. [Checklist de aceitação](docs/TESTING.md).

## Arquitetura e documentação

| Diretório | Responsabilidade |
|---|---|
| `common/src/main/java` | Serviço Spotify, preferências, HUD, UI compartilhada, protocolo de salas, relatórios e notificações de versões |
| `src/main/java` | Adaptador Fabric |
| `versions/forge-1.8.9` | Adaptador Forge e empacotamento legado |
| `src/relay/java` | Coordenador das salas e encaminhamento seguro de relatórios |
| `distribution/` | Manifesto de alvos e catálogo; CI gera preview verificado, publicação nas lojas desativada |
| `scripts/` | Verificações de regressão, evidências e preparação de distribuição |

- [Arquitetura multi-versão](docs/multiversion.md)
- [Relatórios de erro](docs/ERROR-REPORTS.md)
- [Testes e aceitação](docs/TESTING.md)
- [UI compartilhada, histórico e plano](docs/ui/README.md)
- [Fontes de áudio autorizadas](docs/ROOM-AUTHORIZED-AUDIO.md)

Não coloque segredos, credenciais, logs de jogadores ou URLs privadas em commits, issues ou artefatos. Alterações devem ser revisadas por PR; merge, deploy e publicação são etapas separadas.
