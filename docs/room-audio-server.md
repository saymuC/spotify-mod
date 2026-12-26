# Servidor de áudio autorizado das salas

O relay coordena a sala; o servidor de áudio é outro processo, opcional, que
entrega os arquivos locais do administrador diretamente aos convidados.
Não contém músicas, não consulta o Spotify ou YouTube e não aceita URLs
de downloads. Apenas use gravações próprias ou explicitamente licenciadas
para streaming público aos participantes. A compra de mídia para uso pessoal
não autoriza sua redistribuição.

## Preparação do administrador (uma vez)

Java 21 ou superior. Compile com `./gradlew roomAudioJar` e encontre o JAR
em `build/audio/`. Ou baixe o artefato separado da CI.

```sh
java -jar spotify-room-audio.jar --init room-audio
java -jar spotify-room-audio.jar room-audio 8789
```

Antes de iniciar, adicione as gravações MP3 autorizadas ao diretório
`room-audio` e registre cada faixa em `catalog.tsv` em UTF-8 (campos separados
por TAB): URI Spotify da gravação, duração real em milissegundos, nome do MP3
local e descrição da autorização. Uma mesma URI só aparece uma vez.
A declaração é responsabilidade do administrador; o programa não autentica
direitos ou confirma identidade acústica. Não registre versões ao vivo, covers
ou edições distintas da gravação cuja URI é usada. Mantenha a pasta somente para
escrita do operador, sem nomes de caminhos externos, links simbólicos ou URLs.
Reinicie após alterar o catálogo. Um catálogo vazio retorna 404 para toda faixa.

O serviço atende apenas em 127.0.0.1; coloque um proxy reverso HTTPS confiável
na frente de `/stream`, com limites por IP e de tempo de conexão, sem registrar
os parâmetros de requisição, e teste `/health` (204). Configure a URL HTTPS
real no build do mod com `-ProomAudioEndpoint=https://seu-dominio/stream` tanto
no Gradle da versão Fabric quanto no Gradle da versão Forge 1.8.9. O endereço
gerenciado é incorporado ao JAR; nenhuma credencial deve ser empacotada.
O relay continua com a própria URL/chave.

O serviço verifica a URI exata e tolerância da duração, responde com o MP3
original desde o início (o cliente pula até a posição da sala), e não
transcodifica. Há um limite de 16 fluxos simultâneos e 160 MiB por gravação.
Faixas não cadastradas ou arquivos modificados após o carregamento são recusados.
Entrar tarde em uma faixa muito longa pode falhar se o cliente não conseguir
alcançar a posição atual dentro de seu limite de tempo; não há promessa de
sincronia perfeita ou cobertura integral do catálogo Spotify.
Convidados Premium mantêm sua própria reprodução Spotify.
