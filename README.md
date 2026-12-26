# Spotify Mod

Play your Spotify library inside the Minecraft client, using your real Spotify account.

A Fabric client-side mod that embeds [librespot-java](https://github.com/librespot-org/librespot-java)
(an unofficial Spotify Connect client) and exposes playback through an in-game player and `/spotify` commands.

## Requirements

- **Spotify Premium** — the account used must be Premium, otherwise streaming is blocked.
- **JDK 25 or newer to run Gradle.** Fabric Loom for Minecraft 1.21.11 refuses to load on Java 21,
  even though the mod itself is compiled for Java 21. Set `JAVA_HOME` to a JDK 25+ install, or configure your local Gradle JVM.
- Minecraft **1.21.11** + Fabric Loader and [Fabric API](https://modrinth.com/mod/fabric-api) to play.

## Build

```bash
./gradlew build      # output: build/libs/spotify-mod-<version>.jar
./gradlew runClient  # launch a dev client with the mod
```

In IntelliJ: open the folder as a Gradle project, set the Gradle JVM to a JDK 25+ install.


## Usage

Run these client-side (single player or on a server):

```
/spotify ui                        # open player (default key: O)
/spotify login                     # opens a screen to open/copy the auth link; approve once, then it stores credentials
/spotify play spotify:track:<id>   # or a playlist/album URI, or an open.spotify.com link
/spotify pause
/spotify resume
/spotify next
/spotify previous                  # one press restarts, a second within 400ms skips back
/spotify settings                  # preferences and keybindings
/spotify hud                       # toggle now-playing HUD
/spotify volume <0-100>
```

Credentials and the track cache are stored in `<game dir>/config/spotify-mod/`.

After the first `/spotify login`, the mod reconnects automatically every time you enter a world
using the saved credentials. If that saved login stops working, it asks you to run `/spotify login`
again.

## Mini-player and controls

The HUD appears while a track is active, honors Minecraft's hide-HUD setting (F1),
and uses three layouts (compact, wide strip, card) and three sizes (small, medium,
large), with compact/small as the unobtrusive default. The same panel is available in world-interaction screens, including
inventory, chests, crafting menus, signs, books and the Escape pause menu. All use the
same normalized position and active profile. Drag its top handle to move it, or any
border/corner to resize it (60–155%, also limited by viewport). The controls display
the actual current key binding and the progress strip displays elapsed/total time.
Long captions wrap and page rather than silently clipping words. The full player
screen stays fixed: O toggles it (except while typing), X closes it, and the current
search/playlist/scroll is preserved until you leave the world. Open a playlist and
select the small play button for ordered playback or the shuffle button for a randomized queue.
  The active song has a green title and animated bars (visual, not PCM audio analysis).
  Leaving a world closes the local Spotify session; stored credentials are preserved.

### Personalize the miniplayer

Press Numpad Enter (or **Posicionar HUD** in settings) and click the pencil on
the panel. The studio highlights the panel in a central canvas:
- Left checkboxes hide/show any element, preserving its last stored position. Click the name or preview to select it.
- Click and drag an element to move it; drag its yellow lower-right handle to
  resize it. Arrow keys precisely nudge the selected element.
- Cycle six palettes. The inline color fields edit the selected element foreground/background using six-digit HEX or quick swatches. **Painel** selects panel colors. Changes update the preview and autosave. **Restaurar** restores the current format geometry.
- **Perfis** lets you create, select, name, and label up to 24 profiles with
  a custom emoji/symbol. Copy JSON to the clipboard to share, or copy another
  user's JSON and select **Colar JSON** to import as a separate profile.
- Deletion requires confirmation; deleting the last profile creates a clean default.
  Edits autosave periodically while dragging and when released or leaving the screen.
  Renderer fonts may display some emoji as fallback glyphs; the Unicode text is saved.

**Formatos do miniplayer** also lets you create named custom canvases, starting with no visible elements. Add elements with the checkboxes, move/resize the parent in the studio and edit foreground/background colors using the RGB honeycomb, hue strip, saturation/brightness square or HEX. Custom formats autosave and can be copied/imported as appearance-only JSON. The parent is bounded to 96–320 × 52–240 logical pixels; elements remain relative to the panel. The chat keeps the gameplay HUD visible without capturing chat input.

Lyrics for the native queue's next track are prefetched when lyrics are enabled; current and upcoming lookups use separate workers with a 32-entry, five-minute in-memory cache (30 seconds for transient failures). Disconnect discards the cache. The native AP ping deadline is 130 seconds (120 + 10 seconds of grace). If native reconnection has not succeeded after 90 seconds, the mod replaces the stored session once, retrying transient I/O errors after 10, 30 and 60 seconds (four attempts total per outage). Initial stored login failures use the same budget. Each successful reconnection resets the budget; leaving the world or explicitly reconnecting invalidates queued attempts. The player retains the previous volume, shuffle and eligible playback position across replacement attempts; room playback remains controlled by the room. A load exceeding 45 seconds uses the separate bounded playback recovery. Starting a playlist replenishes one upcoming track at a time to reduce Connect state requests. These measures cannot prevent upstream rate limits or guarantee an audio stream during a network outage.

Shortcut labels can be hidden globally in Settings or in the studio with **Painel → Rótulos globais**; select an individual transport button and use **Rótulo da tecla** to override it per format. Hidden labels do not disable the bindings, and the icon uses the full button height. Profile JSON includes the per-element choices, not the global preference.

Connection toasts are queued until the world is visible and deduplicated during native reconnections. Playlist reads retry transient HTTP 502/503/504/408 and recognized socket errors at most twice, never HTTP 429 or authentication errors. Failed library rows retain a clickable placeholder; after repeated failures the remaining metadata requests stop, and partial results are not cached. A native autoplay panic at the end of a track during reconnection schedules a bounded attempt to advance the original context after transport recovery, not to replay the finished track.

The **Simples** format defaults to a transparent panel with cover, title, seek bar and animated bars. All four formats share the editor, with independent saved geometry and color overrides per format. Playlist metadata is cached in RAM for three minutes (up to 24 entries / 12,000 rows), never partial errors, and cleared at disconnect.

Profile JSON is versioned, bounded and validates types. It includes only appearance
and metadata, not credentials, device name or keybindings. Old independent menu
positions migrate to the existing HUD anchor.

All nine shortcuts are configurable in both **Spotify → Configurações → Atalhos / teclas**
and **Minecraft → Options → Controls → Key Binds**. Both edit the exact same
native key mappings, persisted by Minecraft in `options.txt`.

| Default | Action |
|---|---|
| O | Open / close full Spotify UI |
| M | Toggle mini-player HUD |
| Numpad Enter | Move HUD (drag handle; R resets; Esc to return) |
| Numpad 6 | Next |
| Numpad 4 | Restart track; double press within 400 ms = previous |
| Numpad 5 | Pause / resume |
| Numpad + / - or = / - | Volume up / down (5 percentage points) |
| Numpad decimal or . | Toggle lyrics / volume caption |

Playback bindings are handled during gameplay and applicable menus when they do not conflict with native bindings or text input. The open binding also closes the full player when not typing.
The punctuation aliases apply only to the original bindings; a custom physical key takes precedence. For compact keyboards, rebind the other number pad shortcuts in either controls menu.

Preferences are stored in `config/spotify-mod/config.json`, for example:

```json
{
  "deviceName": "Minecraft (Spotify Mod)",
  "audioQuality": "NORMAL",
  "hudEnabled": true,
  "screenPlayerEnabled": true,
  "lyricsEnabled": true,
  "format": "COMPACT",
  "size": "SMALL",
  "hudPosition": {"x": 1.0, "y": 0.0},
  "screenPosition": {"x": 1.0, "y": 0.0}
}
```

Quality: `NORMAL`, `HIGH`, `VERY_HIGH`. Formats: `COMPACT`, `WIDE`, `CARD`.
Size presets: `SMALL`, `MEDIUM`, `LARGE`; the active profile stores a continuous scale and appearance overrides in `hudProfiles`. Position fractions range from 0 to 1 and
are clamped to available GUI space after window/GUI scale changes.
Device name and audio quality apply on the next connection; use the
explicit **Reconectar** button in settings to apply them immediately.
Changing settings never edits `credentials.json`. Corrupt configs are backed up
before defaults are saved.

## Architecture

- `SpotifyService`: session lifetime, playback, scheduling and events.
- `SpotifyBrowser`: search, library, playlist metadata and browser networking.
- `SpotifyScreen`: UI and stale-response guards.
- `MiniPlayers` / `MiniPlayerPanel`: Fabric HUD and world screen hooks, shared rendering.
- `PanelLayout` / `PanelPointer`: shared scaled geometry and captured pointer input.
- `ConfigFile` / `PreferencesStore`: validated JSON, atomic asynchronous persistence.
- `SpotifyKeys`: shared native mappings and playback shortcuts.
- `CoverCache` / `CoverTextures`: bounded resource lifetime and render-thread texture registration.
- `Playhead`, `SpotifyUri` and `LookupResult`: independently testable behavior.

## Testing and builds

- Run `bash scripts/check-core.sh` for offline behavioral checks (JDK 21+).
- Run `./gradlew clean build` for full compilation, JUnit tests and packaging (JDK 25+).
- The GitHub Actions workflow attempts a build on Windows and Linux and uploads test reports and JAR artifacts.
- See [runtime acceptance checklist](docs/TESTING.md) for the real Minecraft and Spotify Premium checks.
- Keep `config/spotify-mod/credentials.json` private; do not commit or share it.

## Unofficial Spotify endpoints

Playback (librespot) and browsing use Spotify's internal, undocumented APIs: Pathfinder
(`api-partner.spotify.com`) for search, spclient for the library and metadata, and
`clienttoken.spotify.com` for the client token. Spotify does not support any of these, so any of
them may change or start refusing requests without notice. When that happens a feature degrades
gracefully instead of breaking the mod: failed or partial searches and library lookups report their status without claiming that no results exist. A search that starts failing with HTTP 412 means Spotify rotated a persisted-query
hash; copy the new hashes into `SpotifyBrowser.TABS`.

## Disclaimer

librespot is an unofficial, reverse-engineered implementation of the Spotify Connect protocol;
Spotify has never supported third-party clients. Using it may violate the Spotify Terms of Service.
Use at your own risk, with your own account.

## Salas de música (experimental)

Abra **Salas de música** pelo ESC, player ou **F7** (configurável no mod e
nos Controles do Minecraft). O protocolo de salas v3 exige versões compatíveis.

### Transporte nativo e relay independente

- **Nativo:** a mesma versão do mod nos clientes e no servidor Fabric (ou mundo
  integrado/LAN). Sem serviço extra. Fabric, sozinho, não conhece os pacotes do mod.
- **Relay:** funciona independentemente do servidor Minecraft, inclusive vanilla,
  desde que os jogadores instalem o mod e conectem ao mesmo relay. Não precisa
  instalar o mod no servidor Minecraft. O relay é um serviço separado que precisa
  estar em execução, não um serviço público já oferecido pelo projeto.
  Em Salas de música, selecione **Configurar conexão** ou **Conexão**, informe o
  endereço HTTPS e a chave de acesso. Desative o relay para voltar ao modo nativo.

O relay usa o mesmo modelo de salas, moderação e fila, com mensagens HTTP JSON
limitadas, polling de 1 s durante a sala, 2 s na lista e timeout de 15 s.
Só envia nome de exibição, identidade derivada por relay e metadados/comandos
da sala — nunca áudio, tokens ou senhas Spotify. O endpoint escolhido recebe
essas informações; use somente relay de confiança. O arquivo
`config/spotify-mod/room-relay.json` contém chave de acesso e segredo de identidade;
não publique nem compartilhe esse arquivo. A identidade é autenticada pelo bearer
aleatório por endpoint, e o nome Minecraft **não** é uma identidade autenticada.
O diretório é compartilhado por todos usuários do mesmo relay, não filtrado
automaticamente pelo endereço Minecraft. Banimentos vinculam-se à identidade local
e ao host e não atravessam relays; reinstalações podem criar nova identidade.

#### Executar o relay

O GitHub Actions publica `spotify-room-relay.jar` separado do mod. Também pode
gerar com `./gradlew relayJar` (Java 21+), em `build/relay/`.
Execute no diretório de dados do serviço:

```sh
# Use uma chave aleatória, secreta, de no mínimo 16 caracteres.
export SPOTIFY_ROOM_RELAY_KEY="SUA_CHAVE_PRIVADA_AQUI"
java -jar spotify-room-relay.jar 8788
```

No PowerShell, use `$env:SPOTIFY_ROOM_RELAY_KEY = "SUA_CHAVE_PRIVADA_AQUI"`.
O serviço escuta somente em 127.0.0.1. Para jogadores remotos, hospede-o em uma
máquina acessível, atrás de um proxy HTTPS com certificado válido, limite de
requisições, limite de corpo de pelo menos 8 KiB e timeout de corpo/resposta
curto. Encaminhe POST /v1/room para 127.0.0.1:8788, preservando Authorization e
X-Room-Key. Não exponha a porta HTTP diretamente nem registre cabeçalhos ou
corpos de autorização. Compartilhe o endereço HTTPS e a chave apenas com
participantes de confiança. HTTP é aceito pelo cliente exclusivamente em
localhost para teste. O relay suporta até 256 sessões ativas; reiniciá-lo encerra
salas temporárias, preservando banimentos no arquivo `spotify-room-bans.txt`.

### Reprodução nas salas

O Host precisa de uma sessão Spotify Premium. O servidor recebe a indicação de
produto do cliente, não uma prova criptográfica de Premium. Cada ouvinte Premium
usa a própria sessão Spotify e mantém a busca, biblioteca e playlists Spotify,
inclusive na sala. Criar uma sala importa a música atual, posição e estado de
pausa/reprodução de forma atômica, sem parar/recarregar a faixa.

Convidados sem Premium podem entrar, acompanhar metadados, editar HUD e sugerir
faixas por link Spotify. Não podem usar o player fora da sala nem hospedar.
O título, artista, duração, progresso e capa pública vêm dos metadados da sala,
independentemente da conta ou do resultado do decodificador. As letras sincronizadas
são buscadas a partir desses metadados pelo serviço LRCLIB existente, quando
disponíveis. O relógio das letras acompanha a posição compartilhada da sala. A
próxima faixa da fila é pré-consultada com o cache existente (até 32 entradas,
5 minutos; falhas por 30 segundos; limpo ao sair do mundo). Capas/ letras
indisponíveis não bloqueiam áudio ou metadados.

#### Streaming direto para convidados (fonte autorizada)

O cliente consulta uma fonte de mídia autorizada e decodifica MP3 em PCM
incrementalmente com o decoder Java já empacotado; envia os frames para o mixer
local em uma thread dedicada. O resolvedor compartilhado aceita adaptadores
explicitamente autorizados pelo administrador e verifica a URI e a posição exatas.
O cache LRU tem até 128 seleções de fonte por cinco minutos e é limpo ao sair
do mundo; não armazena áudio. A origem configurada continua validando os
metadados e a duração a cada abertura. Em caso de erro antes do primeiro frame,
o FFmpeg empacotado no JAR pode decodificar o mesmo fluxo MP3 via pipe
com protocolo restrito; nenhuma URL é fornecida ao processo.
Os JARs gerados pelo CI incluem o FFmpeg 7.1.6 compilado sem suporte a rede para Windows x86-64 e Linux x86-64. O executável é verificado por SHA-256 e extraído em diretório temporário somente na primeira falha do decoder Java. Não há download ou alteração do PATH na máquina do jogador. Builds de desenvolvimento sem o recurso nativo e outras arquiteturas mantêm o fallback opcional do sistema. O caminho Java não depende dele.

O código-fonte correspondente do FFmpeg, com SHA-256 fixado, está em https://ffmpeg.org/releases/ffmpeg-7.1.6.tar.xz; a licença LGPL 2.1, o aviso e o script de compilação são incluídos nos JARs CI. O motor não recebe URLs ou parâmetros de mídia arbitrários; o resolvedor autorizado continua separado.
Tudo continua no mesmo JAR do mod por versão, sem módulos de áudio separados.
Não há adaptador de extração remota ou dependência LavaPlayer adicionada. Cada convidado recebe o próprio fluxo; o Host e
o relay nunca recebem ou retransmitem áudio, cookies, tokens ou credenciais.
Usuários Premium continuam usando sua própria sessão Spotify.

**A fonte de mídia não é fornecida pelo mod.** O administrador deve integrar um
catálogo/serviço que tenha autorização para oferecer as gravações em streaming.
Não há resolvedor/extrator do YouTube nem acesso a conteúdo restrito. Sem uma
fonte configurada ou se uma faixa não estiver disponível, o convidado acompanha
a sala sem áudio integrado. Sem configurar uma fonte, o botão Spotify na sala
abre **somente quando clicado** a faixa atual no player oficial do Spotify.
Essa alternativa não sincroniza o áudio do navegador/app com o Minecraft e
respeita as limitações de reprodução da conta. Não se promete cobertura do
catálogo Spotify. Nenhum JAR adicional de áudio é necessário para essa alternativa.

Para uma distribuição gerenciada sem configuração manual dos convidados, o
administrador pode montar os dois JARs com
`-ProomAudioEndpoint=https://audio.example.org/stream` (substitua pela origem
autorizada real). Nenhuma credencial deve ser incluída no JAR. O launcher
gerenciado também pode provisionar `SPOTIFY_MOD_ROOM_RELAY_URL` e
`SPOTIFY_MOD_ROOM_RELAY_KEY` no processo do jogo; a identidade individual é
gerada e persistida na primeira execução. A chave não deve ser publicada.

Alternativamente, configure uma vez em cada cliente convidado (ou distribua a
configuração com o modpack, após os jogadores concordarem com a origem) no arquivo
`config/spotify-mod/room-audio.json`:

```json
{"endpoint":"https://audio.example.org/stream"}
```

Substitua a URL de exemplo pelo seu serviço autorizado real. A variável
`SPOTIFY_MOD_ROOM_AUDIO_ENDPOINT` no processo do jogo pode sobrescrever essa
configuração. Reinicie o jogo após a configuração. Não coloque tokens ou
credenciais na URL; o endpoint é escolhido localmente, nunca por uma sala.

**Contrato do serviço de mídia:**

- GET para o endpoint com parâmetros URL-encoded `uri` (identificador da
  gravação Spotify), `title`, `artist`, `durationMs` e `startMs` (posição
  solicitada). Apenas metadados da faixa/posição são enviados. O provedor é
  responsável por encontrar a gravação correta e verificar sua licença.
- Responda HTTP 200 com `Content-Type: audio/mpeg` (MP3 independente, mono ou
  stereo, até 48 kHz) e cabeçalhos `X-Room-Track-Uri`,
  `X-Room-Duration-Ms`, `X-Room-Start-Ms` (posição real da primeira amostra).
  A posição inicial deve ser igual ou anterior à solicitada. Se o provedor não
  suportar seek, pode retornar a partir de zero; o cliente descarta frames até
  a posição desejada, com tempo limitado. A faixa deve ter a mesma gravação e
  duração compatível; a declaração do provedor não comprova a identidade
  acústica da gravação.
- Responda 404/403/451 se a gravação estiver indisponível/restrita. Não use
  redirecionamentos; somente HTTPS, com HTTP em 127.0.0.1 para desenvolvimento.
- Limites: até 60 minutos e 160 MiB de dados recebidos por conexão; buffer
  de entrada 32 KiB, PCM por frame, saída JavaSound de aproximadamente 125 ms.
  Até três tentativas em falhas transitórias; acesso negado ou dados
  incompatíveis encerram a tentativa. **Tentar áudio** permite retomar
  explicitamente depois de uma falha. Mute, pausa e saída fecham a conexão;
  troca de posição/track cancela a conexão antiga e abre na posição correta.
- As salas mantêm somente metadados e posição Spotify, independentemente da
  fonte do convidado. Os jogadores não selecionam uma fonte durante o jogo.
  Atualize todos os clientes e o servidor Fabric/relay: protocolo v6.

O Host consulta metadados das sugestões por link/URI e aplica a permissão da fila.
O servidor é autoridade sobre capacidade, PIN, fila, aprovação, administração,
timestamps monotônicos e reserva de reconexão. A expulsão bloqueia reentrada por
10 s; transferência exige indicação Premium e conexão ativa; o banimento persiste
por host e mundo (modo nativo) ou relay. Sem sucessor elegível, a sala fecha.
No modo nativo, servidores dedicados precisam de online-mode.

Os testes verificam modelo, importação de faixa, decodificação de MP3 sintético
em PCM, streaming HTTP de loopback até uma saída simulada, controles, falhas,
cancelamento e cliente Minecraft com fixtures, incluindo capa, título, artista,
letras sincronizadas e pré-busca da próxima faixa sem conta conectada. Isso não comprova reprodução
online de um catálogo real, Spotify Premium, saída sonora de um dispositivo
físico ou sincronização de várias pessoas pela internet. A fonte licenciada,
a disponibilidade do relay e o mixer local precisam de validação real.

### Editor e recuperação

Selecione um elemento no editor e use **Sem fundo** para deixá-lo transparente
sem alterar sua visibilidade, geometria ou controles. O fundo transparente é
preservado em perfis e JSON. **RGB** abre a paleta flutuante (HSV e hexágonos) no
próprio editor; a prévia muda imediatamente. ESC fecha apenas a paleta.

O transporte Spotify pode sofrer timeouts independentes do Minecraft. O cliente
define 10 segundos de tolerância para o ping do access point (120 + 10 segundos,
como no default.toml da librespot). Respeita a reconexão nativa por 90 segundos;
depois tenta substituir a sessão armazenada, com até três novas tentativas em
10, 30 e 60 segundos após falhas transitórias. A primeira conexão com credenciais
salvas usa o mesmo orçamento de quatro tentativas; erros de autenticação,
certificados inválidos e arquivo indisponível não causam novas tentativas.
Não inicia OAuth automaticamente nem remove credenciais. A cada reconexão
bem-sucedida o orçamento é renovado; sair do mundo cancela o trabalho pendente.
O canal Dealer (WebSocket) da dependência 52a8c24215 tem ping a cada 30 segundos,
prazo de resposta fixo de 3 segundos e reconexão após 10 segundos; não oferece
configuração ou listener público de desconexão do Dealer. Esta alteração não
modifica a dependência nem seu temporizador. Uma operação interna bloqueada
pela biblioteca ainda pode atrasar o worker. Falhas externas não podem ser
impedidas nem a reprodução garantida.

Diagnóstico em `logs/latest.log`: `Socket timed out. Reconnecting...` significa
prazo do ping AP vencido; `Failed reading packet!` indica erro de leitura do
transporte, não identifica por si só a causa; `Did not receive ping in 3 seconds`
é o temporizador do Dealer. `Spotify stored-session recovery attempt N/4` e
`retry=true/false` distinguem as novas tentativas do mod e o limite final.

## Multi-version development

See [architecture, builds and acceptance gates](docs/multiversion.md).
The Forge 1.8.9 port is a compatibility preview, not a published or parity-certified release.
Distribution automation is deliberately disabled; the future target matrix is in
[`distribution/targets.json`](distribution/targets.json).
