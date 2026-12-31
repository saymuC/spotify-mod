# Multi-version architecture and release preparation

The project uses a shared source module plus isolated game adapters. The Forge target is a compatibility preview, not a certified release.
Do not install the 1.8.9 port in production until its packaged JVM and graphical client
acceptance gates pass. Keep Java 8 updated; Minecraft 1.8.9/Forge is an old platform.

| Area | Location |
|---|---|
| Spotify service, transport recovery, caches, preferences, room protocol | `common/src/main/java` |
| Identical HUD drawing and geometry (logical GUI pixels) | `HudRenderer`, `HudCanvas`, `PanelLayout` |
| Fabric 1.21.11 adapter, existing screens, native room packets | `src/main/java` |
| Forge 1.8.9 adapter, LWJGL 2, GUI and controls | `versions/forge-1.8.9` |
| Standalone room relay | `src/relay/java` |
| Future release target manifest (disabled) | `distribution/targets.json` |

New ports should implement ClientPlatform and HudCanvas, reuse the common models,
and keep Minecraft dependencies, mappings, entry points and build toolchains in their
own project. Do not simply declare untested Minecraft versions compatible in mod metadata. After Forge
1.8.9 is certified, prioritize a Fabric 1.18.2 adapter (Java 17), then a representative release
from the 1.19/1.20 families and the intervening 1.21 APIs. Certify every exact MC/loader pair
individually before adding it to the manifest.
A Fabric client on a server without this mod needs the existing relay for rooms; the initial
Forge adapter uses the same relay protocol only (no native Forge room server yet).
Keep existing authorized audio endpoints only; no new audio distribution mechanism.

## Próxima etapa: Fabric 1.18+

A primeira porta será **1.18.2 (Java 17)**. Depois, testar versões exatas por família, começando pelas versões abaixo; os demais patches de cada família também precisam de uma avaliação individual antes de serem anunciados. Nenhum alvo abaixo é atualmente suportado ou distribuído, exceto 1.21.11.

| Rodada | Alvos iniciais planejados | Runtime |
|---|---|---|
| 1 | 1.18.2, depois 1.18.1 e 1.18 | Java 17 |
| 2 | 1.19.4, depois 1.19–1.19.3 | Java 17 |
| 3 | 1.20.1, 1.20.4, depois 1.20, 1.20.2–1.20.3 | Java 17 |
| 4 | 1.20.6, 1.20.5 | Java 21 |
| 5 | 1.21.1, 1.21.4, 1.21.5, 1.21.8, depois demais patches até 1.21.10 | Java 21 |
| Referência moderna | 1.21.11 (já integrado) | Java 21 |

Cada adaptador terá projeto isolado, dependências/mod metadata exatas, teste de compilação e smoke offline, e JAR identificado pela versão. As versões do Java 17 devem validar também o bytecode/API do core compartilhado e todas as dependências empacotadas; não basta mudar a declaração no manifest. O dono testa com uma instância limpa e sua própria conta, usando a matriz de aceitação abaixo. Somente então o alvo entra em `distribution/targets.json` e nos catálogos de atualização. Para cada plataforma nova, registre explicitamente seu identificador no seletor de updates e no normalizador de relatórios. Uma plataforma desconhecida não recebe mais links de outro loader.


## Building
- Fabric: JDK 25 runs the existing root wrapper; Java 21 runtime.
- Forge: JDK 17 runs the dedicated Gradle 8.8 wrapper; Java 8 is the target runtime.
  Install Java 8 as well for the packaged runtime probe. From root:
  `bash versions/forge-1.8.9/gradlew -p versions/forge-1.8.9 clean build`
  The legacy build targets JVM 17 at compile time and downgrades/shades the final bytecode
  to Java 8, then remaps the Minecraft references. Verify every final class has major
  version <=52. The Java 8 runtime probe tests real packaged core/config/JSON.
  The preview keeps a 32-cover cache (~18 MiB maximum raw RGBA vs ~72 MiB in modern).
  Java 8, Forge, lib isolation and downgrade compatibility must be checked before distribution.

## Acceptance matrix
- [ ] Root build, offline regression suites and graphical 1.21.11 client fixture.
- [ ] Legacy Forge build, final bytecode scan and actual Java 8 runtime probe.
- [ ] Run the dedicated real-client offline smoke (see below), then manual unmodded multiplayer acceptance.
- [ ] HUD preset comparison at GUI scale 1–4, Unicode, long titles/lyrics, pause, chat, containers,
  overlay hitboxes, drag/resize, editor color transparency and JSON round trip.
- [ ] Key rebind both ways, punctuation, held keys, double previous, text-field conflicts.
- [ ] All browser tabs, cached searches/playlists, editor/profile flows and room administration
  compared against the modern version. The legacy screens are newly implemented, not yet parity certified.
- [ ] Room cross-version relay integration, host migration, guest metadata, queue, bans, reconnect and logout.
- [ ] Real Spotify Premium authentication/playback, several track changes, network outage and recovery.
- [ ] Measure FPS/frame time and memory with/without HUD on a low-end 1.8.9 client;
  geometry microbenchmarks alone do not prove game performance.

Both loaders now use the shared music-room screen by default; shared player, settings, HUD,
element editing, shortcuts and authorization are opt-in. The error-report screen uses the shared UI
on both loaders. Native Forge room transport, full visual parity and client performance measurement
remain outstanding. Do not mark these items as implemented or tested
until verified.

## Graphical fixture
Run `bash versions/forge-1.8.9/gradlew -p versions/forge-1.8.9 -PlegacySmoke legacyClientSmoke`
with Java 8 and 17 installed (use Xvfb with software OpenGL in Linux CI).
The fixture is in a separate test-only mod loaded against the downgraded development
JAR, creates a flat world, uses synthetic metadata and a generated cover, and captures
screenshots of all five HUD formats (including Custom), chat, inventory, pause, editor, settings, rooms and reporting.
It does not authenticate or fetch any music. A successful run is not full interaction
or production-launcher certification.

## Manual 1.8.9 client acceptance (not yet executed)
Use a separate game directory with current Java 8 and Forge 11.15.1.2318.
The Forge preview is client-only; Fabric API is not needed on that target.
Do not reuse credentials from CI or add them to the repository.
1. Launch a new local world, open the player with O and rooms with F7. Verify close/toggle,
   commands, settings and the pause-menu shortcut. Connect your own Premium account only
   for the real playback tests.
2. Import the same appearance JSON from the modern client; inspect all five formats at each
   supported GUI scale, including a long title, hidden/transparent elements, shortcut labels,
   dragging, resizing, color changes and shutdown/restart persistence.
3. Verify play/pause/seek, volume with numpad and ordinary punctuation, double previous,
   search, playlist navigation, shuffle, synchronized lyrics and network recovery.
4. Join a server without the mod using configured relay on both clients. Verify queue,
   suggestions, people/invites, host transfer only to Premium, ban/kick, and logout cleanup.
   Guest audio only works where an authorized endpoint is available; never infer support
   for every song or arbitrary platform.
5. Compare F3 frame time/FPS and heap usage in the same world with HUD off/on for at least
   five minutes; keep GUI scale, render distance and other mods fixed. Check that cover cache
   stays bounded, the editor's palette textures are reused, and disconnect unloads textures.
   Capture paired screenshots and measured values; do not present CPU mock timings as FPS.

## Future publication (disabled)
CI now stages a checksummed preview bundle on each PR and successful main build using the actual Fabric Linux and Forge artifacts. No store upload, API token, store account or project ID has been added.
The target manifest records loader, exact Minecraft versions, channel, JVM, artifact path and required dependencies. The generated distribution plan uses a target-specific version number (for example, 0.1.0+forge-1.8.9) and does not declare Fabric API for Forge.
After both artifacts are built, run `python scripts/prepare-distribution.py --output dist-preview`
to validate exact loader/version/bytecode, copy the two JARs and write SHA-256 hashes, the optional source commit, a dry-run next patch candidate and
`release-plan.json`. Use `--target forge-1.8.9` to stage only that target. The script does not
contact any external service. Run `python scripts/test-prepare-distribution.py` for its fixtures.
Once the owner asks to launch, create projects on Modrinth and CurseForge (or select
their IDs), configure scoped Actions secrets and a protected publishing environment, require a
version tag/approved release and successful per-target CI, and upload exactly the remapped
JAR, dependencies metadata, changelog and checksums. Keep the preview alpha until certified.
Never upload from pull requests; never publish unsupported versions or expose keys.

### Ativação futura (após homologar a matriz)

1. Reservar uma versão numérica única por merge aprovado, a partir da última versão **publicada/reservada**. Serializar o fluxo; usar um tag/registro durável para reaproveitar a mesma versão em retries e não gerar duplicatas. O campo `nextVersionCandidate` no preview atual é uma previsão, não uma reserva nem um incremento automático.
2. Compilar todos os alvos homologados com esse número, inclusive metadata interna, e executar CI completo. Gerar o bundle imutável com SHA-256 e SHA do commit; falhar antes de publicar se algum alvo estiver ausente.
3. Somente após aprovação do ambiente protegido, usar tokens separados, com menor privilégio, e IDs reais de Modrinth/CurseForge. Mapear versão exata, loader, dependências requeridas e canal de cada artefato; submeter somente os JARs verificados.
4. Persistir os recibos por destino/alvo. Se houver publicação parcial, retomar apenas os uploads faltantes com o mesmo número; não anunciar antes de todas as entregas previstas. Atualizar o catálogo oficial com links reais somente após confirmação de disponibilidade.

A configuração permanece `publicationEnabled: false` nesta rodada; o novo job de CI **não** conecta às lojas. Não habilitar a automação sem validar as APIs oficiais, os projetos e os segredos de publicação.



## Notificações de novas versões

O cliente consulta o arquivo público `distribution/updates.json` na branch `main` do repositório oficial via HTTPS, sem redirecionamento, credenciais, identificadores do jogador ou dependência do coordenador. A consulta ocorre em background ao entrar em um mundo, repete após seis horas (30 minutos após falha) e pode ser solicitada manualmente a cada 30 segundos. Cada nova versão é anunciada uma vez por execução do jogo. Uma resposta ausente, inválida ou incompatível não impede jogar. A tela mostra a situação, a versão instalada e os links disponíveis; não baixa, executa ou substitui arquivos. Para desabilitar as consultas (inclusive em fixtures offline), use `-Dspotify.update.offline=true` nos argumentos JVM.

O catálogo alternativo `distribution/updates-preview.json` permite notificar novas versões de teste sem publicar nas lojas. Está habilitado para a versão 0.1.2 nas duas variantes e aponta exclusivamente para os builds do repositório no GitHub Actions (o download de artefatos pode exigir login). Ao alterar `mod_version` em uma PR com builds aprovados, mantenha as duas entradas de preview iguais; a validação do CI rejeita divergências. Não confunda preview com publicação oficial. Clientes 0.1.0 consultam apenas o catálogo oficial; instale a versão 0.1.1 uma vez para ter a nova lógica. Para testar o toast sem uma atualização real, use **Testar aviso** em `/spotify updates`. A simulação não altera a versão instalada nem o catálogo.

O catálogo de publicações oficiais começa desativado (`enabled: false`, lista vazia). Depois que os JARs oficiais forem aprovados e **efetivamente publicados**, uma PR de publicação deve habilitar o catálogo e adicionar as entradas correspondentes. Exemplo de estrutura (versões e slugs são apenas ilustrativos):

```json
{
  "schema": 1,
  "enabled": true,
  "releases": [
    {
      "target": "fabric-1.21.11",
      "channel": "release",
      "version": "0.2.0",
      "links": {
        "modrinth": "https://modrinth.com/mod/EXEMPLO",
        "curseforge": "https://www.curseforge.com/minecraft/mc-mods/EXEMPLO",
        "github": "https://github.com/saymuC/spotify-mod/releases/tag/v0.2.0"
      }
    }
  ]
}
```

Use `forge-1.8.9` com canal `alpha` para Forge enquanto a distribuição for preview. Os canais/targets são isolados. Use o **mod_version** numérico MAJOR.MINOR.PATCH, não o número de versão da loja com sufixo de target (ex.: `0.2.0+forge-1.8.9`). Inclua somente links reais dos projetos publicados (pode omitir uma loja); não inclua tokens nem URLs de download. Valide com `python scripts/check-update-manifest.py`; o CI verifica também o leitor em Java. Não habilite antes de confirmar que a versão correspondente está acessível na loja. A automação de publicação permanece desabilitada e separada da notificação.
