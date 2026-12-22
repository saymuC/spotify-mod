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

Lyrics for the native queue's next track are prefetched when lyrics are enabled; current and upcoming lookups use separate workers with a 32-entry, five-minute in-memory cache (30 seconds for transient failures). Disconnect discards the cache. If Spotify transport fails or a load exceeds 45 seconds, the player reports the issue and attempts bounded recovery after connectivity returns. Starting a playlist replenishes one upcoming track at a time to reduce Connect state requests. These measures cannot prevent upstream rate limits or guarantee an audio stream during a network outage.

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
nos Controles do Minecraft). O protocolo de salas v4 exige versões compatíveis.

### Transporte nativo e relay independente

- **Nativo:** a mesma versão do mod nos clientes e no servidor Fabric (ou mundo
  integrado/LAN). Sem serviço extra. Fabric, sozinho, não conhece os pacotes do mod.
- **Relay:** funciona independentemente do servidor Minecraft, inclusive vanilla,
  desde que os jogadores instalem o mod e conectem ao mesmo relay. Não precisa
  instalar o mod no servidor Minecraft. O relay é um serviço separado que precisa
  estar em execução, não um serviço público já oferecido pelo projeto.
  Em Salas de música, selecione **Configurar relay** ou **Relay...**, informe o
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

### Salas de música (gratuitas, catálogo automático)

Clique em **Criar sala**, informe nome, capacidade e permissões. O catálogo
Audius é selecionado automaticamente, inclusive para hosts Premium. Não há
seletor de fonte nem rótulos do provedor na interface de salas. Host e participantes não precisam de
Spotify Premium ou conta Audius para consultar e ouvir faixas públicas disponíveis
anonimamente. Use **+ Faixa** ou **Abrir player** para buscar pelo nome/artista
no catálogo Audius e inserir faixas na fila, conforme a permissão da sala.
Todas as pessoas reproduzem o próprio stream MP3 autorizado pela API oficial
(`https://api.audius.co/v1`), sem instalar FFmpeg, baixar arquivos manualmente
ou transmitir áudio pelo host/relay. As salas Audius não importam, pesquisam,
traduzem ou reproduzem faixas do Spotify: cada sala tem uma fonte imutável.

O áudio é decodificado incrementalmente com o JLayer (fork GDX já incluído no
librespot) e uma saída JavaSound;
há um stream por cliente, buffer de entrada de 32 KiB e buffer PCM solicitado
de aproximadamente 125 ms (o mixer pode escolher outro tamanho). O áudio não
é gravado no disco. A entrada tardia e o seek avançam por frames decodificados
e podem levar mais tempo em músicas longas; seek para trás reabre o stream.
Falhas temporárias têm até três tentativas com espera; restrição de acesso é
terminal para o ciclo. Se houver falha, o player permite **Tentar áudio** novamente
sem sair da sala. Não há recuperação automática ilimitada. Faixas pagas, privadas, bloqueadas ou indisponíveis não são contornadas.
A busca devolve até 25 resultados públicos e aceita faixas de até 60 minutos.
A fila já contém os metadados da próxima faixa; o áudio dela começa a carregar
quando a reprodução muda (sem pré-download). O catálogo e a disponibilidade
não são equivalentes ao Spotify; a integração não garante todas as músicas.

O Host Audius pode transferir a sala a qualquer participante conectado, sem
Premium, e mantém as permissões, PIN, expulsão e banimento existentes.
Atualize o mod em todos os clientes e, conforme o transporte, no servidor
Fabric ou relay: a versão 4 do protocolo distingue os catálogos.

### Compatibilidade interna: salas Spotify e reprodução local (modo anterior)

A criação de salas pelo player usa somente o modo automático descrito acima.
O protocolo mantém o modo anterior explicitamente para compatibilidade e regressões;
não há opção na interface para criá-lo. Nesse modo, o Host precisa de uma sessão Spotify Premium. O servidor recebe a indicação de
produto do cliente, não uma prova criptográfica de Premium. Cada ouvinte Premium
reproduz na própria sessão Spotify. Criar uma sala importa a música atual,
posição e estado de pausa/reprodução de forma atômica, evitando parar/recarregar
a faixa. Se os metadados ainda não estiverem completos, aguarde o carregamento.

Convidados sem Premium podem entrar, acompanhar metadados, editar HUD, sugerir
faixas e ouvir com uma **gravação local autorizada** da mesma faixa.
Na sala, acesse **Áudio local → Copiar caminho WAV**. Salve seu arquivo em
`config/spotify-mod/room-audio/<id Spotify>.wav`.
O próprio cliente reproduz o WAV: nenhuma transferência de áudio, captura ou
extração do Spotify. WAV PCM 16-bit mono/stereo, 44,1 ou 48 kHz, até 64 MiB,
com duração compatível. Para converter uma gravação local que você tem
autorização para reproduzir, opcionalmente use FFmpeg:

```sh
ffmpeg -i "minha-gravacao-autorizada.flac" -ar 44100 -ac 2 -c:a pcm_s16le "CAMINHO_COPIADO.wav"
```

O FFmpeg não é instalado nem executado pelo mod. O modo local não busca
automaticamente músicas protegidas em outros serviços; se o arquivo estiver
ausente, incorreto ou não houver dispositivo de áudio compatível, o convidado
permanece sem áudio. Volume local, pause, seek, troca de faixa e saída são
sincronizados com a sala sem transmitir áudio. Há um limite de uma faixa aberta
por cliente, e carregamento fora da thread de renderização.

O Host consulta metadados das sugestões por link/URI e aplica a permissão da fila.
O servidor é autoridade sobre capacidade, PIN, fila, aprovação, administração,
timestamps monotônicos e reserva de reconexão. A expulsão bloqueia reentrada por
10 s; transferência exige conexão ativa (e indicação Premium no catálogo Spotify); o banimento persiste
por host e mundo (modo nativo) ou relay. Sem sucessor elegível, a sala fecha.
No modo nativo, servidores dedicados precisam de online-mode.

Os testes verificam modelo, importação de faixa, WAV sintético, decodificação de
MP3 sintético, saída PCM simulada, falhas, HTTP real em loopback e o cliente
Minecraft com fixtures. A API Audius ao vivo e o mixer físico não fazem parte do CI.
Isso não comprova reprodução real Spotify Premium, saída sonora de um dispositivo
específico ou sincronização de várias pessoas pela internet. A licença de cada
gravação e a disponibilidade do relay precisam ser verificadas.

### Editor e recuperação

Selecione um elemento no editor e use **Sem fundo** para deixá-lo transparente
sem alterar sua visibilidade, geometria ou controles. O fundo transparente é
preservado em perfis e JSON. **RGB** abre a paleta flutuante (HSV e hexágonos) no
próprio editor; a prévia muda imediatamente. ESC fecha apenas a paleta.

O transporte Spotify pode sofrer timeouts independentes do Minecraft. O cliente
respeita a reconexão nativa; se ela ficar interrompida por 90 segundos, tenta uma
única recuperação da sessão armazenada por mundo, sem iniciar um fluxo OAuth.
Falhas externas não podem ser impedidas nem a reprodução garantida.
