Spotify Mod — Plano diretor de UI/UX e arquitetura multiplataforma
Repositório: saymuC/spotify-mod
Versões: Minecraft 1.21.11 (Fabric) e Minecraft 1.8.9 (Forge)
Escopo: reconstrução das interfaces, experiência do usuário, padronização visual, animações, desempenho e manutenção multiplataforma.

A proposta é transformar a interface do Spotify Mod em um sistema de interface próprio, modular, reutilizável e independente da versão do Minecraft.

Sua ideia de criar uma espécie de API interna para a UI faz bastante sentido. Entretanto, eu iria além: não compartilharia somente as funções responsáveis por desenhar os componentes, mas também a composição das telas, os estados visuais, as animações, os eventos de interação, o posicionamento e as regras de navegação.

Assim, não seria necessário desenvolver uma interface para a 1.21.11 e posteriormente tentar reproduzi-la na 1.8.9. Existiria uma única interface, executada por dois adaptadores gráficos diferentes.
1. Diagnóstico do projeto atual
Acessei o repositório pelo GitHub e analisei a estrutura da branch main, incluindo os arquivos de renderização compartilhada, as interfaces de Party e a documentação multiplataforma.

Existe uma base arquitetural bastante útil no projeto. Não precisamos começar do zero.
1.1. O que já existe
Arquivo ou diretório	Responsabilidade atual
common/	Código compartilhado entre versões
HudCanvas.java	Abstração de primitivas gráficas
HudRenderer.java	Renderização compartilhada da HUD
PlayerScreenRenderer.java	Renderização compartilhada do player e das letras
PlayerScreenLayout.java	Geometria compartilhada do player
MusicRoomsScreen.java	Interface de salas da versão moderna
LegacyRoomsScreen.java	Interface de salas da versão 1.8.9
PartyClient.java	Cliente compartilhado do sistema de Party
versions/forge-1.8.9/	Implementação específica da versão antiga
1.2. Por que as interfaces são diferentes?
Encontrei uma diferença estrutural importante.

A interface moderna, MusicRoomsScreen.java, possui aproximadamente 384 linhas e utiliza componentes nativos da versão moderna, como Button, EditBox e GuiGraphics.

Já a LegacyRoomsScreen.java, com aproximadamente 203 linhas, utiliza LegacyScreen, GuiTextField e implementações específicas da versão antiga.

Isso significa que as duas versões não possuem somente renderizadores diferentes. Elas possuem implementações diferentes das próprias telas.
Arquitetura atual simplificadaMinecraft 1.21.11
Fabric
MusicRoomsScreen
Layout e componentes modernos

Minecraft 1.8.9
Forge
LegacyRoomsScreen
Layout e componentes legados


PartyClient — código compartilhado
Dados e funcionalidades das salas
O sistema funcional é compartilhado, mas a apresentação não.
A própria documentação multiplataforma do repositório reconhece que os menus legados utilizam layouts nativos simplificados e que a paridade visual completa ainda precisa ser certificada.

Portanto, o problema não deve ser resolvido simplesmente ajustando cores, botões ou tamanhos da versão 1.8.9. É necessário corrigir a arquitetura responsável por produzir essas interfaces.
2. Objetivos e regras inegociáveis
Requisito	Prioridade
Mesma interface nas duas versões	Crítica
Preservação do sistema de áudio	Crítica
Preservação da lógica funcional de Party	Crítica
Reconstrução completa da UI de Party	Crítica
Componentes reutilizáveis	Crítica
Baixo consumo de recursos na 1.8.9	Crítica
Navegação intuitiva	Alta
Animações fluidas	Alta
Personalização visual	Alta
Acessibilidade	Alta
Facilidade de adicionar novas versões	Alta
Documentação técnica	Alta
Testes de regressão visual e funcional	Crítica
2.1. Sistemas protegidos
Durante a implementação deste plano, os seguintes sistemas não deverão ser refatorados:
- Motor de áudio e decodificação.
- Resolução de fontes de música.
- Sincronização de reprodução.
- Comunicação entre participantes.
- Coordenador das salas.
- Protocolos de comunicação e transporte.
- Autenticação do Spotify.
- Regras funcionais de permissões, filas e administração de salas.
A nova UI poderá consumir informações e executar comandos já disponibilizados por esses sistemas, mas não deverá alterar como eles funcionam internamente.

Abrir, fechar, redimensionar ou navegar pelas interfaces não poderá interromper uma música ou desconectar o jogador de uma sala.
3. Pesquisa de UI/UX e referências da comunidade
O projeto não deve seguir apenas tendências estéticas. Cada decisão visual precisa resolver um problema de utilização.
3.1. Fundamentos profissionais
Referência	Aplicação no Spotify Mod
Nielsen Norman Group	Consistência, prevenção de erros e feedback de ações
Xbox Accessibility Guidelines	Navegação previsível, acessibilidade e foco
Material Design Motion	Animações naturais, rápidas e coerentes
Fabric Rendering Documentation	Compatibilidade e eficiência gráfica
Comunidade Minecraft	Escalabilidade, personalização e legibilidade
As heurísticas de Jakob Nielsen serão utilizadas como critérios de revisão de todas as telas. As diretrizes de acessibilidade da Xbox servirão como referência específica para interfaces de jogos.
NN/G+1

3.2. Feedback real de jogadores
Encontrei relatos públicos de jogadores que demonstram problemas relevantes para o desenvolvimento do mod.
Feedback encontrado	Solução proposta
Escala 2 muito pequena e escala 3 muito grande	Escala independente e ajustável
Interfaces desproporcionais entre versões	Sistema único de layout
Dificuldade para ler interfaces pequenas	Tipografia e tamanho configuráveis
Mods interferindo na escala da interface	Isolamento das transformações gráficas
Preferências diferentes para a mesma resolução	Personalização sem alterar o layout-base
Em uma discussão da comunidade Minecraft, um jogador relata não conseguir encontrar um tamanho confortável entre as escalas disponíveis. Em outra discussão, jogadores apresentam preferências diferentes de escala mesmo utilizando 1080p.
reddit.com+2


Esses relatos são evidências qualitativas, não uma pesquisa representativa dos usuários do Spotify Mod. Por isso, o plano também incluirá testes diretamente com jogadores do mod.
3.3. Princípios obrigatórios
Princípio	Regra
Lei de Jakob	Utilizar padrões de interação familiares ao jogador
Lei de Fitts	Ações importantes devem ser fáceis de selecionar
Lei de Hick	Evitar excesso de opções simultâneas
Proximidade de Gestalt	Agrupar elementos relacionados
Hierarquia visual	Destacar a informação mais importante
Divulgação progressiva	Exibir opções avançadas quando necessárias
Consistência	Componentes iguais devem funcionar igualmente
Feedback imediato	Toda interação deve produzir uma resposta visual
A interface precisa ser bonita, mas o jogador não deve precisar aprender a utilizá-la por meio de um tutorial.
4. Nova identidade visual — Spotify UI Design System
A proposta visual é combinar a identidade de um aplicativo moderno de música com a praticidade de uma interface de jogo.
4.1. Referências visuais


Spotify Desktop
Organização musical e hierarquia de conteúdo.


Discord
Organização social e gerenciamento de participantes.


Essential Mod
Integração de interfaces modernas ao Minecraft.


Lunar Client
Personalização de HUD dentro do jogo.

Esses produtos serão referências de interação e organização, não modelos para cópia integral de suas interfaces ou assets.
4.2. Paleta de cores
Background
Fundo principal
#101214

Surface
Painéis e componentes
#191C20

Elevated
Menus e elementos elevados
#24282E

Border
Bordas e divisores
#353B43

Accent
Ações principais
#1ED760

Text primary
Texto principal
#F5F7FA

Text secondary
Informações secundárias
#AAB2BF

Warning
Avisos
#F4B860

Danger
Erros e ações destrutivas
#F06470


Todas as cores serão armazenadas em Design Tokens, permitindo alterar o tema de toda a aplicação sem modificar diretamente os componentes.
4.3. Regras de aparência
Propriedade	Padrão inicial
Bordas arredondadas	4–12 unidades lógicas
Espaçamentos	4, 8, 12, 16, 24 e 32
Bordas	1 unidade
Ícones	16–24 unidades
Botões	24–36 unidades de altura
Fonte	Família compartilhada entre versões
Sombras	Leves e opcionais
Blur	Desativado por padrão
Escala personalizada	75% a 150%, sujeita ao espaço disponível
Contraste textual	Alvo mínimo de 4,5:1 para textos comuns
Os valores são iniciais e deverão ser calibrados em screenshots reais do Minecraft, não somente em protótipos.
5. Arquitetura da API interna de interfaces
Esta é a parte mais importante de todo o plano.

A nova arquitetura será denominada provisoriamente Spotify UI Core — SUI Core.

Não será uma API HTTP, serviço externo ou biblioteca que o jogador precisará instalar. Será um framework interno de componentes gráficos, incorporado ao próprio JAR de cada versão.
5.1. Arquitetura proposta
Shared UI Screens
Party · Player · Settings · HUD Studio
Uma única implementação de cada tela
Component Library
Buttons · Cards · Inputs · Lists · Modals · Tabs
Layout Engine


Animation Engine


Input & Focus


Theme & Typography



UiRenderBackend
Contrato gráfico independente do Minecraft
Fabric Backend
GuiGraphics / render pipelineMinecraft 1.21.11


Forge Backend
LWJGL 2 / renderização legadaMinecraft 1.8.9




A interface não precisará saber se está sendo executada no Fabric ou no Forge.

Somente o adaptador gráfico precisará saber.
5.2. Estrutura proposta de diretórios
spotify-mod/
│
├── common/
│   └── src/main/java/com/saymuc/spotifymod/
│       ├── client/
│       │   └── ... sistemas existentes
│       │
│       └── ui/
│           ├── core/
│           ├── render/
│           ├── layout/
│           ├── animation/
│           ├── input/
│           ├── theme/
│           ├── typography/
│           ├── components/
│           ├── navigation/
│           ├── accessibility/
│           ├── state/
│           ├── assets/
│           ├── binding/
│           └── screens/
│               ├── party/
│               ├── player/
│               ├── settings/
│               ├── playlists/
│               ├── login/
│               └── hud/
│
├── src/main/
│   └── .../
│       └── ui/platform/
│           ├── FabricUiBackend.java
│           ├── FabricUiHost.java
│           └── FabricInputAdapter.java
│
├── versions/forge-1.8.9/
│   └── src/main/
│       └── .../
│           └── ui/platform/
│               ├── ForgeUiBackend.java
│               ├── ForgeUiHost.java
│               └── ForgeInputAdapter.java
│
└── docs/ui/


Os nomes apresentados são propostas de implementação, não arquivos que já existam no repositório.
5.3. API gráfica compartilhada
O projeto já possui HudCanvas.java, que demonstra que essa abordagem é viável dentro da arquitetura atual.

A nova API poderá aproveitar esse conceito e evoluí-lo para interfaces completas.

Exemplo de contrato:
public interface UiRenderBackend {

    void pushTransform();

    void popTransform();

    void translate(float x, float y);

    void scale(float x, float y);

    void rect(Rect bounds, int color);

    void roundedRect(
        Rect bounds, float radius, int color
    );

    void gradient(
        Rect bounds, int startColor, int endColor
    );

    void text(
        String text, float x, float y, TextStyle style
    );

    void image(
        TextureHandle texture, Rect bounds
    );

    void icon(
        IconId icon, Rect bounds, int color
    );

    void pushClip(Rect bounds);

    void popClip();

    TextMetrics measureText(
        String text, TextStyle style
    );
}


As implementações deverão respeitar as diferenças dos pipelines gráficos. O Minecraft moderno possui um modelo de preparação e submissão de estados de renderização significativamente diferente do OpenGL legado.
GitHub+1


Não devemos simplesmente importar funções OpenGL da 1.8.9 para a 1.21.11.
5.4. Como uma tela será construída
Exemplo conceitual de composição:
UiScreen roomBrowser = ui.screen("party.browser");

roomBrowser.content(
    ui.column()
        .gap(12)
        .children(
            ui.heading("Salas de música"),

            ui.row()
                .children(
                    ui.tabs("Servidor", "Amigos"),
                    ui.button("Criar sala")
                        .primary()
                        .onClick(actions::openCreateRoom)
                ),

            ui.searchField("Buscar salas..."),

            ui.virtualList(roomCards)
        )
);


O mesmo código produzirá a interface nas duas versões.

Não existirão dois códigos independentes definindo as posições de cada botão, painel ou campo de texto.
5.5. Decisão de arquitetura
Utilizaria uma árvore de componentes persistente, no modelo retained-mode UI, com alterações incrementais.

Isso significa:
- A árvore de componentes não será recriada a cada frame.
- Somente elementos alterados serão recalculados.
- Layouts poderão ser armazenados em cache.
- Componentes fora da área visível não precisarão ser desenhados.
- Animações atualizarão apenas propriedades necessárias.
- Eventos de entrada serão direcionados ao componente correto.
Evitaria incorporar Chromium, Electron, JavaFX ou um navegador interno. Essas soluções introduziriam dependências e custos desnecessários, principalmente na versão 1.8.9.
6. Biblioteca de componentes
Todos os elementos gráficos deverão ser construídos utilizando a API interna.
Spotify UI — Component System
Demonstração visual dos componentes propostosBOTÕESCriar sala

Cancelar
Encerrar sala


CAMPOS DE TEXTOBuscar salas de música...


ABASServidor

Amigos

Convites


CONTROLESPermitir adicionar músicas

Capacidade

8

FEEDBACKMúsica adicionada à fila.



6.1. Catálogo de componentes
Categoria	Componentes
Básicos	Label, Icon, Image, Divider, Surface
Interação	Button, IconButton, Toggle, Checkbox
Entrada	TextField, SearchField, PasswordField, NumberInput
Navegação	Tabs, Sidebar, Breadcrumb, BackButton
Layout	Row, Column, Grid, Stack, ScrollContainer
Listas	VirtualList, TrackRow, RoomCard, MemberRow
Informação	Tooltip, ProgressBar, StatusIndicator
Feedback	Toast, Skeleton, EmptyState, ErrorState
Sobreposição	Modal, Popup, Dropdown, ContextMenu
Personalização	Slider, ColorPicker, KeybindInput
Música	AlbumCover, TrackInfo, LyricsPanel, PlayerBar
Party	RoomHeader, MemberList, QueuePanel, InviteCard
6.2. Estados de interação
Cada componente interativo deverá suportar os estados:
Estado	Comportamento
Default	Aparência normal
Hover	Destaque suave
Pressed	Feedback de pressão
Focused	Contorno de foco visível
Disabled	Aparência desabilitada e explicação
Loading	Indicador de processamento
Selected	Seleção visual persistente
Error	Mensagem e destaque do problema
Não será permitido criar botões personalizados diretamente dentro de uma tela, ignorando a biblioteca compartilhada.
7. Reconstrução completa da UI de Party
A Party deverá ser tratada como um produto social integrado ao player, e não como um conjunto de menus isolados.

A navegação principal continuará utilizando o nome Salas de música.
7.1. Fluxo de navegação
Menu principalSalas de músicaServidorAmigosConvitesCriar salaDetalhes da salaEntrar na salaSala ativaFila de músicasParticipantesConfiguraçõesBuscar músicasGerenciar participanteSair ou encerrar





Fechar a interface e sair da sala serão ações completamente distintas.
7.2. Tela inicial — descoberta de salas
O jogador deverá conseguir encontrar uma sala, identificar o anfitrião, verificar a ocupação e entrar sem navegar por menus desnecessários.
Salas de música

Ouça suas músicas favoritas com outros jogadores.Servidor

Amigos

Criar sala



Buscar por nome ou jogador


Salas disponíveis · 3Night Sessions
Host: Saymon
3/8
Entrar


Space Song

PvP & Chill
Host: Alex
5/10
Entrar


505

Só os amigos
Host: Steve
2/6
Entrar


Tocando agora

Meus convites

2 pendentes


Wireframe conceitual com informações fictícias. A exibição da faixa dependerá dos metadados já fornecidos pelo sistema existente.Requisitos
- Abas Servidor e Amigos.
- Pesquisa por nome de sala e anfitrião.
- Indicador de ocupação.
- Identificação de sala protegida por PIN.
- Estado de sala cheia.
- Lista com rolagem virtualizada.
- Atualização sem perder a posição da lista.
- Preservação da pesquisa ao voltar de outra tela.
- Área de convites facilmente acessível.
- Estados claros para ausência de salas ou falha de conexão.
7.3. Tela de criação de sala
Criar sala

Configure uma sala para ouvir música com seus amigos.Nome da sala
Capacidade
Quantidade máxima de participantes
8

[x] Permitir que outros jogadores adicionem músicas
[ ] Proteger sala com PIN
Você será o anfitrião e poderá gerenciar os participantes conforme as permissões existentes.


Criar sala


Protótipo interativo de apresentação. Os limites de capacidade são ilustrativos; a implementação utilizará os limites reais de RoomProtocol, sem alterar as regras do sistema.Regras da tela
Cada opção terá seu próprio espaço, descrição e controle. Não haverá vários campos comprimidos em uma única linha.

Caso o usuário não possua os requisitos para criar uma sala, a interface deverá informar o motivo utilizando o estado retornado pelo sistema existente.
7.4. Tela da sala ativa
Essa será a interface central da Party.
Night Sessions
● Sala ativa · 3 de 8 jogadores



TOCANDO AGORASpace Song
Beach House


2:235:20

Participantes

Saymon
Anfitrião

Alex
Na sala

Steve
Na sala



A seguir

505
Arctic Monkeys

All I Need
Radiohead

Good Looking
Suki Waterhouse




Você é o anfitrião
Encerrar sala



Conceito visual da sala ativa. Controles de reprodução, ordenação e administração serão apresentados exclusivamente quando suportados pelas permissões e comandos atuais.Comportamento esperado
A tela deverá responder claramente a cinco perguntas:
1. Qual música está tocando?
2. Quem está na sala?
3. O que será tocado a seguir?
4. Quais ações eu posso executar?
5. Qual é o estado atual da minha conexão?
Não será necessário navegar por vários menus apenas para descobrir essas informações.
7.5. Demais interfaces de Party
Interface	Funcionalidade visual
Participantes	Avatares, nomes, funções e menus contextuais
Convites	Lista, aceitação, recusa e estados pendentes
Fila	Capas, músicas, artistas e responsáveis pela inclusão, quando disponíveis
Sugestões	Solicitações e decisões já suportadas
Configurações	Nome, capacidade, proteção e permissões
Administração	Transferência de host, expulsão e banimento
Entrada protegida	Campo de PIN e feedback de validação
Confirmação	Modais para ações destrutivas
Reconexão	Estado visual de recuperação
Sala indisponível	Explicação e retorno à lista
O sistema também deverá apresentar os estados de áudio já existentes sem confundir presença na sala com reprodução local bem-sucedida. Estar conectado não significa necessariamente estar ouvindo.
8. Animações e microinterações
As animações deverão possuir um propósito. Não basta adicionar efeitos visuais aleatórios para fazer a interface parecer moderna.

O Material Design recomenda transições suficientemente rápidas para não atrasar a interação, utilizando curvas de aceleração e desaceleração naturais.
Material Design

8.1. Animation Engine
O motor de animações deverá ser completamente compartilhado entre as versões.

Deverá suportar:
- Interpolação de valores numéricos e cores.
- Alterações de opacidade.
- Translação e escala.
- Curvas de aceleração personalizadas.
- Transições interrompíveis e reversíveis.
- Animações simultâneas.
- Redução ou desativação global de movimentos.
- Atualização baseada no tempo real, independentemente do FPS.
8.2. Catálogo de animações
Animação	Duração proposta	Efeito
Hover	100 ms	Transição de cor
Pressionar botão	80 ms	Escala de 98%
Abrir interface	200 ms	Fade e deslocamento
Fechar interface	140 ms	Fade-out
Trocar aba	160 ms	Indicador deslizante
Abrir modal	180 ms	Fade e escala
Abrir menu contextual	120 ms	Expansão suave
Adicionar música	200 ms	Entrada do elemento
Alterar capa	250 ms	Crossfade
Notificação	180 ms	Entrada lateral
Barra de progresso	Contínua	Interpolação visual
Letras da música	180–300 ms	Transição entre versos
8.3. Demonstração interativa
NormalReduzidoDesativado






 Reproduzir animaçãoExemplo da abertura de um painel, com diferentes preferências de movimento.
A animação não deverá bloquear cliques ou exigir que o usuário aguarde seu término para realizar outra ação.

A 1.8.9 terá as mesmas animações da versão moderna. A otimização ocorrerá na implementação gráfica, e não na remoção arbitrária de recursos visuais.
9. Padronização das demais interfaces
Embora a Party seja a prioridade, seria contraproducente criar um framework compartilhado e manter o restante do mod utilizando interfaces duplicadas.
9.1. Escopo completo
Interface	Refatoração planejada
Player principal	Layout, componentes, capa, progresso e controles
Miniplayer	Renderização e comportamento compartilhados
Letras	Tipografia, alinhamento e animações
Playlists	Cards, busca, rolagem e navegação
Configurações	Categorias organizadas e pesquisa local
HUD Studio	Editor visual unificado
Formatos de HUD	Pré-visualização dos presets
Perfis	Importação, exportação e gerenciamento
Cores	Seletor RGB, HEX, opacidade e pré-visualização
Atalhos	Captura de teclas e identificação de conflitos
Login	Estados de autenticação e mensagens claras
Party	Reconstrução completa
9.2. HUD e personalização
As funcionalidades anteriormente solicitadas para personalização deverão ser preservadas, incluindo:
- Ajustes individuais de cores.
- Transparência de fundos sem ocultar ícones.
- Alinhamento de textos.
- Tamanho de fontes.
- Posicionamento e redimensionamento.
- Atalhos exibidos abaixo dos controles.
- Presets compartilhados.
- Animações de letras.
- Importação e exportação de perfis JSON.
- Comportamento consistente ao abrir chat, inventário e menu de pausa.
O HudRenderer já existente deverá ser migrado ou integrado gradualmente à nova biblioteca, evitando descartar funcionalidades que já estão implementadas.
10. Como garantir a mesma aparência entre versões
Compartilhar componentes não será suficiente se cada versão utilizar fontes, medidas, ícones e regras de posicionamento diferentes.

A paridade deverá acontecer em várias camadas.
Camada	Estratégia de unificação
Layout	Uma implementação compartilhada
Tipografia	Mesmos arquivos de fonte e métricas
Ícones	Mesmo atlas de texturas
Cores	Mesmos Design Tokens
Animações	Mesmo Animation Engine
Posicionamento	Mesmo sistema de coordenadas
Interações	Mesmo Input Manager
Navegação	Mesmo Navigation Controller
Estados	Mesmos ViewModels
Configurações	Mesmo esquema de preferências
10.1. Renderização específica por versão
Característica	1.21.11	1.8.9
Loader	Fabric	Forge
Runtime	Java 21	Java 8
Renderização	Pipeline moderno	OpenGL legado
Entrada	APIs modernas	LWJGL 2
Interface-base	Compartilhada	Compartilhada
Recursos visuais	Compartilhados	Compartilhados
Layout	Compartilhado	Compartilhado
A documentação atual do projeto indica que o build legado utiliza um processo de transformação de bytecode para compatibilidade com Java 8. A nova biblioteca deverá respeitar esse processo e possuir testes executados sobre o JAR final.
10.2. Fontes compartilhadas
A fonte padrão do Minecraft pode sofrer alterações entre versões e resource packs.

Para assegurar consistência:
- Utilizar uma fonte redistribuível com licença adequada, como Inter.
- Empacotar atlas de glifos compartilhados.
- Utilizar as mesmas métricas de texto.
- Suportar acentos, Unicode e nomes de jogadores.
- Implementar fallback previsível.
- Preservar a possibilidade de utilizar a fonte do Minecraft como opção.
Uma fonte compartilhada evita que um texto ocupe 100 unidades na versão moderna e 120 unidades na versão antiga, causando diferenças de alinhamento.
10.3. Layout responsivo
A UI deverá adaptar-se ao espaço lógico disponível, independentemente da resolução física do monitor.
Exemplo de adaptação responsiva da sala ativaLayout amplo
Player central, navegação lateral e fila simultânea.Layout compacto
Mesmos componentes, reorganizados por abas para preservar legibilidade.
Largura lógica inicial	Layout
Abaixo de 480	Compacto
480–759	Intermediário
760 ou superior	Amplo
Esses pontos de quebra deverão ser ajustados após testes reais, especialmente nas escalas mais altas da GUI do Minecraft.

A adaptação será definida pelo espaço disponível, nunca pela versão do Minecraft.
11. Gerenciamento de estados da interface
Um dos problemas mais comuns em interfaces de jogos é misturar renderização, atualização de informações e execução de comandos.

A arquitetura deverá separar essas responsabilidades.
PartyClient existenteSnapshot somente leituraPartyViewModelPartyScreen compartilhadaUiActionDispatcherAdaptador de comandosexistentes





11.1. PartyViewModel
Responsável exclusivamente por preparar as informações necessárias à interface:
public final class PartyViewModel {

    private RoomUiState room;
    private List<RoomCardState> directory;
    private List<MemberUiState> members;
    private List<TrackUiState> queue;

    private ConnectionUiState connection;

    private boolean loading;
    private String errorMessage;
}


O ViewModel não deverá implementar regras de sincronização, áudio ou permissões. Deverá representar os estados fornecidos pelo sistema existente.
11.2. Estados explícitos
Estado	Resposta visual
Carregando salas	Skeleton ou indicador de carregamento
Sem salas	Mensagem e opção de criar
Conectando	Botão temporariamente indisponível
Sala ativa	Informações atualizadas
Reconectando	Aviso não bloqueante
Comando pendente	Feedback no controle correspondente
Música indisponível	Aviso específico de reprodução
Sem permissão	Explicação junto à ação
Erro de conexão	Mensagem e opção de tentar novamente
A distinção entre permissões e falhas reais é especialmente importante. Há relatos na própria comunidade Spotify de participantes sem conseguir controlar a reprodução mesmo quando as permissões estavam habilitadas.
Spotify Community


Portanto, a interface não deverá assumir que uma ação funcionou apenas porque o jogador tinha permissão para executá-la.
11.3. Segurança de integração
O fluxo de integração deverá seguir estas regras:
- Renderização nunca dispara comandos de áudio.
- Abrir uma tela nunca recria uma sessão.
- Fechar uma tela nunca encerra uma sala automaticamente.
- Atualizar a interface não reinicializa o player.
- Redimensionar a janela não duplica listeners.
- Um clique não pode enviar dois comandos.
- A UI não possui acesso direto ao transporte de rede.
- Comandos existentes continuam sujeitos às validações originais.
12. Desempenho e otimização
Considerando que a 1.8.9 é uma versão importante para a base de usuários do mod, ela deverá ser utilizada como referência de desempenho mínimo.

Não quero que o resultado seja uma interface bonita que prejudique o desempenho de quem joga PvP.
12.1. Orçamento de renderização
Orçamento total disponível por frame30 FPS

33.33 ms


60 FPS

16.67 ms


120 FPS

8.33 ms


144 FPS

6.94 ms


240 FPS

4.17 ms



A 240 FPS, o jogo possui apenas 4,17 ms para produzir um frame completo. Isso demonstra por que efeitos visuais mal implementados podem prejudicar jogadores competitivos.
12.2. Metas iniciais de desempenho
Indicador	Meta proposta
Custo CPU adicional da HUD, p95	Até 0,25 ms/frame
Custo CPU adicional de menus estáticos, p95	Até 0,50 ms/frame
Custo CPU adicional da Party ativa, p95	Até 1,00 ms/frame
Redução de FPS com HUD ativa	Até 3%
Redução de FPS com Party aberta	Até 5%
Memória adicional da nova UI, sem cache de capas	Até 16 MiB
Operações bloqueantes na render thread	Zero
Requisições de rede durante renderização	Zero
Crescimento contínuo de memória	Zero
Essas são metas de engenharia, não resultados medidos. A validação deverá ocorrer em computadores reais.
12.3. Estratégias de otimização
Técnica	Benefício
Dirty flags	Recalcular apenas elementos alterados
Layout caching	Evitar cálculos repetitivos
Virtual scrolling	Desenhar apenas itens visíveis
Texture atlas	Reduzir trocas de texturas
Batching	Reduzir chamadas gráficas compatíveis
Text measurement cache	Evitar medir os mesmos textos
Lazy loading	Carregar recursos quando necessários
Bounded cache	Limitar o consumo de memória
Clipping	Evitar desenhar elementos fora da tela
Resource disposal	Liberar recursos não utilizados
Animation culling	Não animar elementos invisíveis
Operações proibidas dentro do render loop
// Não realizar operações semelhantes durante render().

downloadAlbumCover();

loadImageFromDisk();

requestRoomDirectory();

new NetworkClient();

parseConfigurationFile();

Thread.sleep(100);


Essas operações não deverão fazer parte do processamento de cada frame.
12.4. Perfis de efeitos
Efeito	Desempenho	Equilibrado	Visual
Animações básicas	Sim	Sim	Sim
Bordas arredondadas	Sim	Sim	Sim
Transições de cores	Sim	Sim	Sim
Sombras	Não	Leves	Sim
Blur de fundo	Não	Não	Opcional
Gradientes	Sim	Sim	Sim
Efeitos decorativos	Não	Limitados	Sim
Crossfade de capas	Opcional	Sim	Sim
O perfil Equilibrado será a configuração inicial proposta para ambas as versões.

A seleção de perfil não deverá alterar a posição dos componentes ou remover funcionalidades.
13. Acessibilidade e qualidade da experiência
As diretrizes de acessibilidade da Xbox recomendam contraste adequado, navegação consistente e alternativas para elementos que utilizam movimento contínuo. Também recomendam não depender exclusivamente de cores para comunicar informações.
XBOX Game Development Documentation+2

13.1. Funcionalidades obrigatórias
Funcionalidade	Requisito
Escala independente	Ajustar sem modificar a escala global do Minecraft
Contraste elevado	Tema dedicado
Movimento reduzido	Alternativa às animações normais
Navegação por teclado	Tab, Shift+Tab, Enter e ESC
Foco visível	Indicação clara do elemento selecionado
Tooltips	Identificação dos ícones
Texto configurável	Tamanho ajustável
Daltonismo	Status acompanhados por texto ou ícones
Campos protegidos	PIN e informações sensíveis ocultados
Idiomas	Preservação das traduções existentes e expansão gradual
13.2. Tratamento de atalhos
O Input Manager deverá converter eventos diferentes das APIs do Minecraft em eventos internos equivalentes.
public interface UiInputHandler {

    boolean onMouseDown(UiPointerEvent event);

    boolean onMouseUp(UiPointerEvent event);

    boolean onMouseMove(UiPointerEvent event);

    boolean onScroll(UiScrollEvent event);

    boolean onKeyDown(UiKeyEvent event);

    boolean onCharacterTyped(int codePoint);
}


Deverá existir tratamento específico para teclas especiais, numpad, caracteres acentuados, seleção de texto e conflitos entre campos de texto e atalhos do player.

Ao digitar o nome de uma sala, por exemplo, pressionar uma tecla configurada para pausar a música não deverá executar esse comando.
14. Pesquisa direta com jogadores
A pesquisa realizada até aqui fornece fundamentos profissionais e feedbacks públicos de produtos relacionados. Porém, para validar a experiência específica do Spotify Mod, será necessário envolver seus próprios jogadores.
14.1. Grupo inicial
Sugiro começar com 12 a 20 participantes, distribuídos entre:
- Jogadores de Minecraft 1.8.9.
- Jogadores de Minecraft 1.21.11.
- Usuários de computadores de baixo desempenho.
- Jogadores competitivos.
- Usuários que nunca utilizaram o mod.
- Usuários familiarizados com o mod atual.
Esse grupo será adequado para identificar problemas qualitativos iniciais, mas não para representar estatisticamente toda a comunidade.
14.2. Testes de usabilidade
Cada participante deverá executar tarefas sem receber instruções sobre onde clicar.
Tarefa	Meta inicial
Encontrar o menu Salas de música	Até 5 segundos
Encontrar e entrar em uma sala	Até 15 segundos
Criar uma sala simples	Até 30 segundos
Adicionar música à fila	Até 15 segundos
Identificar o anfitrião	Até 5 segundos
Encontrar configurações	Até 10 segundos
Alterar uma permissão	Até 15 segundos
Sair da sala	Até 5 segundos
Os tempos não incluem atrasos de rede ou processamento do servidor.
14.3. Indicadores de UX
Conclusão das tarefas≥ 95%
Sem ajuda externa

SUS — Usabilidade≥ 85
Escala de 0 a 100

Ações críticas acidentais0
Nos testes de aceitação

Paridade dos fluxos100%
Entre as duas versões


14.4. Perguntas para os participantes
Ao final de cada sessão, serão coletadas respostas sobre:
- Facilidade de encontrar funcionalidades.
- Clareza das informações.
- Qualidade das animações.
- Legibilidade dos textos.
- Facilidade de configurar uma sala.
- Sensação de desempenho.
- Funcionalidades difíceis de encontrar.
- Preferência entre a interface antiga e a nova.
- Problemas encontrados durante a utilização.
A pesquisa poderá ser conduzida inicialmente por meio do Discord e das Issues do GitHub, sem introduzir telemetria obrigatória no mod.
15. Plano de testes
Não será suficiente compilar os dois JARs e verificar se o jogo inicia.

A nova UI necessita de testes funcionais, visuais, arquiteturais e de desempenho.
15.1. Testes automatizados
Categoria	O que deverá ser validado
Layout	Posicionamento, proporção e redimensionamento
Componentes	Estados, interação e foco
Animações	Duração, interpolação e interrupção
Input	Mouse, teclado, rolagem e atalhos
Navegação	Histórico, retorno e fechamento
ViewModels	Conversão correta dos estados existentes
Party	Comandos emitidos corretamente
Memória	Liberação de recursos e limites de cache
Java 8	Compatibilidade do JAR legado
Java 21	Compatibilidade da versão moderna
Configurações	Migração e persistência
15.2. Golden Screenshot Tests
Este será um dos mecanismos principais para evitar que as interfaces voltem a ficar diferentes.

O sistema deverá produzir screenshots utilizando dados de teste determinísticos:
fixtures/
├── party-browser.json
├── party-active-host.json
├── party-active-guest.json
├── party-create.json
├── party-reconnecting.json
├── party-empty.json
└── long-texts-unicode.json


Cada fixture deverá ser renderizada nas duas versões.
Fixture compartilhadaFabric 1.21.11Forge 1.8.9Screenshot modernoScreenshot legadoComparador visualDentro da tolerância?Aprovar testeBloquear mergeSimNão





Critérios de comparação
- Mesmas dimensões lógicas dos componentes.
- Mesmas posições e alinhamentos.
- Mesmos textos e fontes.
- Mesmas cores.
- Mesmas áreas clicáveis.
- Mesmos estados visuais.
- Mesma fase de animação no momento da captura.
- Pequena tolerância para diferenças de rasterização entre GPUs.
A meta inicial será obter SSIM de pelo menos 0,99 em capturas normalizadas, complementado por testes geométricos com tolerância máxima de uma unidade lógica.

Uma métrica isolada de similaridade não será suficiente para aprovar a interface.
15.3. Matriz de resoluções
Resolução	Escalas de GUI
854 × 480	Disponíveis e suportadas
1280 × 720	1, 2, 3 e Auto
1366 × 768	1, 2, 3 e Auto
1920 × 1080	1, 2, 3, 4 e Auto
2560 × 1440	Todas disponíveis
3840 × 2160	Todas disponíveis
A matriz deverá respeitar as escalas efetivamente suportadas por cada versão.
15.4. Testes de Party entre versões
Host	Participante	Cenário
1.21.11	1.21.11	Sala moderna
1.8.9	1.8.9	Sala legada
1.21.11	1.8.9	Compatibilidade cruzada
1.8.9	1.21.11	Compatibilidade cruzada
Em todos os cenários serão testados:
- Criação e entrada.
- Convites.
- Permissões.
- Atualizações da fila.
- Transferência de anfitrião.
- Expulsão e banimento.
- Reconexão.
- Fechamento da interface durante reprodução.
- Redimensionamento durante reprodução.
- Troca de telas durante reprodução.
Os testes deverão comprovar que a refatoração visual não introduziu regressões no sistema de áudio.
16. Proteção do código existente
A melhor maneira de garantir que não ocorram mudanças indevidas no áudio é implementar restrições automatizadas no próprio repositório.
16.1. Módulos protegidos
Os seguintes arquivos e áreas deverão ser incluídos em uma lista de proteção, ampliada após o inventário completo das dependências:
Arquivo ou sistema	Política
PlaybackSync.java	Não modificar
PartyClient.java	Preservar implementação
RoomManager.java	Não modificar
RoomProtocol.java	Não modificar
RoomRelay.java	Não modificar
RoomServer.java	Não modificar
RelayWire.java	Não modificar
Motor de áudio	Não modificar
Resolvedores de áudio	Não modificar
FFmpeg e decodificadores	Não modificar
Autenticação	Não modificar
Se a UI necessitar de um dado que atualmente não está disponível, a implementação deverá primeiro procurar uma solução por meio das interfaces públicas ou adaptadores existentes.

Qualquer alteração necessária em um módulo protegido deverá ser tratada como exceção de escopo e submetida à sua aprovação.
16.2. Pipeline de proteção
O GitHub Actions deverá verificar:
- Arquivos protegidos modificados.
- Dependências proibidas no módulo de UI.
- Referências a APIs específicas do Minecraft no código compartilhado.
- Falhas em testes existentes.
- Divergências de screenshots.
- Compatibilidade do bytecode.
- Dependências novas desnecessárias.
A camada compartilhada de UI não poderá importar diretamente:
net.minecraft.*
net.minecraftforge.*
net.fabricmc.*
org.lwjgl.*


Somente os adaptadores de plataforma poderão utilizar essas dependências.
17. Roadmap completo de implementação
A reconstrução deverá ser incremental. Reescrever todas as interfaces simultaneamente aumentaria significativamente o risco de regressão.
Roadmap proposto — 12 fases00

Auditoria e baseline
Inventário das interfaces, funcionalidades, dependências e capturas atuais.

01

Pesquisa e Design System
Tokens, tipografia, ícones, protótipos e fluxos de UX.

02

UI Core
Árvore de componentes, layout, estados e ciclo de vida.

03

Adaptadores gráficos
Fabric, Forge, coordenadas, texturas e clipping.

04

Component Library
Botões, campos, listas, modais e navegação.

05

Motion e Accessibility
Animações, escalabilidade, foco e movimento reduzido.

06

Party — descoberta
Servidor, amigos, convites, criação e entrada.

07

Party — sala ativa
Fila, participantes, administração e estados.

08

Player e navegação musical
Player, letras, playlists e pesquisa.

09

HUD Studio e configurações
Miniplayer, cores, presets, perfis e atalhos.

10

Validação multiplataforma
Screenshots, benchmarks, testes reais e feedback.

11

Documentação e finalização
Remover duplicações, revisar arquitetura e preparar builds.


17.1. Entregáveis por fase
Fase	Entregável obrigatório
00	Relatório técnico e screenshots de referência
01	Design System e protótipos
02	Núcleo compartilhado com testes unitários
03	Renderização equivalente nas duas versões
04	Catálogo funcional de componentes
05	Motor de animações e navegação
06	Nova descoberta de salas
07	Party completamente reconstruída
08	Player e playlists unificados
09	HUD e configurações unificadas
10	Evidências de desempenho e paridade
11	Documentação final e dois JARs validados
Nenhuma fase deverá ser considerada concluída somente porque o código foi escrito.
18. Documentação técnica
O projeto deverá possuir uma documentação própria para o sistema de interfaces.
docs/ui/
├── README.md
├── MASTER-PLAN.md
├── CURRENT-UI-AUDIT.md
├── UX-RESEARCH.md
├── DESIGN-SYSTEM.md
├── DESIGN-TOKENS.md
├── COMPONENT-CATALOG.md
├── MOTION-GUIDELINES.md
├── ACCESSIBILITY.md
├── UI-ARCHITECTURE.md
├── RENDER-BACKENDS.md
├── LAYOUT-ENGINE.md
├── INPUT-SYSTEM.md
├── STATE-MANAGEMENT.md
├── PARTY-UX.md
├── PERFORMANCE.md
├── TESTING.md
├── VERSION-PARITY.md
├── MIGRATION-GUIDE.md
├── CONTRIBUTING-UI.md
└── adr/
    ├── 001-shared-ui-core.md
    ├── 002-render-backends.md
    ├── 003-shared-typography.md
    └── 004-domain-isolation.md


Os arquivos ADR (Architecture Decision Records) registrarão as decisões arquiteturais, suas justificativas e alternativas consideradas.

Isso permitirá que outro desenvolvedor compreenda o projeto sem depender exclusivamente de quem implementou a interface.
18.1. Documentação de componentes
Cada componente deverá informar:
Campo	Descrição
Nome	Identificação do componente
Finalidade	Quando utilizá-lo
API	Propriedades e métodos disponíveis
Estados	Aparências e comportamentos
Exemplo	Código de utilização
Acessibilidade	Requisitos de foco e contraste
Desempenho	Restrições de renderização
Testes	Cobertura e critérios de aceitação
19. Regras para desenvolvimento futuro
Estas regras deverão impedir que o problema atual volte a ocorrer.
1. Nenhuma nova tela poderá ser implementada duas vezes.
2. Nenhum componente deverá depender diretamente da versão do Minecraft.
3. Nenhuma cor deverá ser definida arbitrariamente dentro das telas.
4. Nenhuma animação deverá depender da quantidade de FPS.
5. Nenhuma requisição de rede deverá ocorrer durante a renderização.
6. Nenhum recurso gráfico deverá permanecer em memória desnecessariamente.
7. Nenhuma alteração visual deverá modificar regras de negócio.
8. Nenhuma diferença visual entre versões deverá ser aceita sem justificativa documentada.
9. Nenhuma funcionalidade existente deverá ser removida durante a migração.
10. Nenhum merge deverá ocorrer com testes obrigatórios falhando.
11. Nenhuma versão deverá ser declarada compatível sem testes reais.
12. Nenhuma dependência externa deverá ser adicionada sem justificar seu custo.
13. Nenhum recurso de acessibilidade deverá existir exclusivamente em uma versão.
14. Nenhuma publicação deverá ocorrer automaticamente nesta etapa.
20. Gerenciamento no GitHub
Sugiro utilizar uma branch exclusiva para a reconstrução:
refactor/unified-ui-system


Os commits deverão seguir uma organização semelhante a:
docs(ui): define cross-version UI architecture
feat(ui): implement shared component tree
feat(ui): introduce layout and theme engines
feat(ui): implement Fabric rendering backend
feat(ui): implement Forge rendering backend
feat(ui): add shared animation engine
feat(party-ui): rebuild room discovery screen
feat(party-ui): rebuild active room interface
refactor(ui): migrate player screens
refactor(ui): unify HUD studio and settings
test(ui): add cross-version screenshot checks
perf(ui): optimize rendering and resource caching
docs(ui): finalize developer documentation


A migração deverá manter uma possibilidade temporária de retorno à interface antiga durante o desenvolvimento, até que a nova arquitetura passe pelos critérios de aceitação.

O código legado duplicado deverá ser removido somente após a certificação das novas telas.
21. Definition of Done
Checklist de aceitação do projeto0 de 20

0%

Arquitetura
[ ] UI Core compartilhado
[ ] Adaptador Fabric funcional
[ ] Adaptador Forge funcional
[ ] Ausência de dependências Minecraft na UI Core
Interface e experiência
[ ] Party completamente reconstruída
[ ] Todas as telas visualmente padronizadas
[ ] Animações equivalentes
[ ] Layout responsivo
[ ] Acessibilidade implementada
[ ] Personalização preservada
Estabilidade
[ ] Sistema de áudio preservado
[ ] Sistema funcional de Party preservado
[ ] Testes de regressão aprovados
[ ] JAR legado validado em Java 8
[ ] JAR moderno validado em Java 21
Qualidade
[ ] Screenshots comparados
[ ] Benchmarks dentro das metas
[ ] Testes com jogadores realizados
[ ] Documentação completa
[ ] Dois builds finais validados
 Copiar checklist em Markdown
22. Referências utilizadas
Fonte	Área de aplicação
Nielsen Norman Group	Heurísticas de usabilidade
Xbox Accessibility — UI Navigation	Navegação em jogos
Xbox Accessibility — Contrast	Contraste visual
Xbox Accessibility — Motion	Movimento e acessibilidade
Material Design — Motion	Transições e animações
Fabric — Rendering Concepts	Pipeline gráfico moderno
Spotify Jam	Experiência musical compartilhada
Spotify Community	Feedback de usuários
Minecraft Community	Problemas de escala
Documentação atual do mod	Arquitetura multiplataforma
23. Resultado esperado
Arquitetura atual
Implementações parcialmente duplicadasInterfaces diferentes

Manutenção duplicada

Inconsistência visual

Adaptações manuais

Risco de divergências

Maior custo para novas versões


Arquitetura proposta
UI centralizada e compartilhadaInterfaces equivalentes

Componentes reutilizáveis

Design System único

Adaptadores independentes

Testes de paridade

Expansão facilitada



No futuro, caso você queira adicionar suporte à 1.18.2, 1.20.1 ou outra versão do Minecraft, não será necessário reconstruir toda a interface novamente.

O trabalho estará concentrado na implementação do adaptador da nova versão e na sua certificação.