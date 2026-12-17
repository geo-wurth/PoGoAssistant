# PoGoAssistant

O **PoGoAssistant** é uma plataforma modular em Android (Kotlin + Jetpack Compose) que implementa um overlay flutuante e um serviço de acessibilidade para calibração visual e execução de arremessos *Curvaball* no Pokémon GO.

> **Aviso:** Este projeto utiliza exclusivamente APIs oficiais do Android (`WindowManager`, `AccessibilityService` e `MediaProjection`) para fins de estudo e experimentação de gestos e interfaces sobrepostas, sem modificação de binários ou injeção de código em aplicativos de terceiros.

---

## 1. Funcionalidades Principais

- **Bolha Flutuante e Painel Sobreposto:** Controles arrastáveis sobre o jogo via `SYSTEM_ALERT_WINDOW`, mantidos ativos por um *Foreground Service* dedicado.
- **Perfis de Distância (*Presets*):** Alternância rápida entre categorias pré-configuradas para diferentes distâncias de captura: `CLOSE`, `MEDIUM`, `FAR`, `FLYING_HIGH`, `DYNAMAX` e `CUSTOM`.
- **Gesto *Curvaball* em 2 Estágios:** Deslocamento da origem da Pokébola `(0.50, 0.89)` para a base inferior esquerda, execução de giro prévio (`spinRotations = 2`, raio de `8%` da largura da tela) para ativação do efeito de curva e *flick* diagonal até o ponto de soltura.
- **Calibração em 2 Estágios:**
  1. **Menu Central de Seleção:** Escolha entre 5 variáveis de lançamento (`Ângulo de Abertura (X)`, `Altura / Alcance (Y)`, `Velocidade do Lançamento`, `Arrasto para Esquerda (X)` e `Descida na Base (Y)`).
  2. **Janela Flutuante Móvel:** Card compacto e arrastável exibindo apenas o slider vertical da variável selecionada e o botão `💾 SALVAR`.
- **Visualização Gráfica até o Ponto de Soltura:** Renderização em `Canvas` sobre a tela mostrando em tempo real a origem da Pokébola, o caminho de arraste até a base, a referência circular do *spin*, o vetor do *flick* e as linhas guia de altura (`Y`) e ângulo (`X`) exatamente até o ponto de soltura.

---

## 2. Arquitetura do Projeto

O repositório segue uma arquitetura modular com separação entre contratos, runtime de overlay/acessibilidade e plugins de jogo:

```text
PoGoAssistant/
├── app/                            # Aplicativo host (Dashboard Compose, permissões e MatrixApplication)
├── core-api/                       # Contratos puros (GamePlugin, TelemetrySource, OverlayState, VisualAlert)
├── core-runtime/                   # Runtime (OverlayWindowManager, Foreground Service, AccessibilityService, UI de calibração)
└── plugins/
    └── plugin-pokemongo/           # Plugin Pokémon GO (PokemonGoPlugin, ThrowProfile, CurvaballGestureBuilder e testes)
```

- **`app`**: Interface em Jetpack Compose (`MainActivity`) para diagnóstico e concessão de permissões do sistema, seleção de plugin e inicialização do serviço sobreposto, além do registro de plugins em `MatrixApplication`.
- **`core-api`**: Define os contratos `GamePlugin`, `PluginMetadata`, `TelemetrySource`, `TelemetryPacket`, `OverlayState` e `VisualAlert`.
- **`core-runtime`**: Gerencia a janela flutuante (`OverlayWindowManager`), o serviço em primeiro plano (`MatrixAssistantService`), o despacho de gestos via acessibilidade (`MatrixAccessibilityService` / `GestureDispatcher`), o token de captura de tela (`ScreenCaptureManager`), o catálogo `PluginRegistry` e os componentes visuais (`OverlayBubbleAndPanel`).
- **`plugins:plugin-pokemongo`**: Implementa `PokemonGoPlugin`, os modelos de parâmetros (`ThrowProfile.kt`: `ThrowParameters`, `DistanceCategory`, `SpinDirection`), o construtor de trajetória (`CurvaballGestureBuilder.kt`) e os testes unitários (`CurvaballGestureBuilderTest.kt`).

---

## 3. Requisitos e Tecnologias

- **Linguagem:** Kotlin `1.9.23`
- **Android Gradle Plugin (AGP):** `8.3.2`
- **UI:** Jetpack Compose (BOM `2024.04.00`) + Material 3
- **Assincronismo:** Kotlinx Coroutines `1.8.0`
- **SDK Android:** `minSdk = 26` (Android 8.0) | `compileSdk = 34` | `targetSdk = 34`
- **JDK:** Java 17 ou superior (compatibilidade de bytecode configurada para `JavaVersion.VERSION_17`)

---

## 4. Como Compilar e Testar

1. **Clone o repositório:**
   ```bash
   git clone https://github.com/<seu-usuario>/PoGoAssistant.git
   cd PoGoAssistant
   ```

2. **Configure o ambiente local:**
   - Abra o projeto no **Android Studio** ou crie um arquivo `local.properties` na raiz apontando para o seu Android SDK (`sdk.dir=...`).
   - Caso utilize compilação via linha de comando, verifique a propriedade `org.gradle.java.home` em `gradle.properties` e ajuste-a para o caminho do seu JDK instalado, se necessário.

3. **Execute os testes unitários:**
   - Linux/macOS:
     ```bash
     ./gradlew test
     ```
   - Windows (PowerShell / CMD):
     ```powershell
     .\gradlew.bat test
     ```

4. **Gere o APK de depuração:**
   - Linux/macOS:
     ```bash
     ./gradlew assembleDebug
     ```
   - Windows (PowerShell / CMD):
     ```powershell
     .\gradlew.bat assembleDebug
     ```
   O APK será gerado em `app/build/outputs/apk/debug/app-debug.apk`.

---

## 5. Permissões Android Utilizadas

- **`SYSTEM_ALERT_WINDOW`**: Obrigatória para exibir a bolha flutuante, o painel de ações e o canvas de calibração sobre outros aplicativos.
- **`BIND_ACCESSIBILITY_SERVICE`**: Necessária para o `MatrixAccessibilityService` executar os gestos simulados de toque e deslize na tela (`dispatchGesture`).
- **`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` e `FOREGROUND_SERVICE_MEDIA_PROJECTION`**: Mantêm o `MatrixAssistantService` ativo em segundo plano e habilitam o suporte à captura de tela via `MediaProjection`.
- **`POST_NOTIFICATIONS`**: Exigida no Android 13+ (API 33+) para exibir a notificação persistente do serviço em primeiro plano.

---

## 6. Extensibilidade (Novos Plugins)

Para adicionar suporte a outro jogo ou modo de assistência:

1. Crie um novo módulo Gradle em `plugins/<meu-plugin>` com dependência para `:core-api`.
2. Implemente a interface `GamePlugin` definindo `metadata`, `telemetrySource`, `observeOverlayState()` e `executeAction()`.
3. Inclua o módulo em `settings.gradle.kts` e registre a instância no `PluginRegistry` dentro de `MatrixApplication.kt`.
