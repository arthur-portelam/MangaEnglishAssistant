# Manga English Assistant

Aplicativo Android nativo com assistente flutuante sobreposto a leitores de mangá/quadrinhos. Captura um trecho selecionado da tela, extrai o texto offline via **Google ML Kit OCR**, normaliza quebras de linha de balões de fala e fornece explicações pedagógicas de inglês para alunos nível **A1–A2** com **Gemini via Firebase AI Logic**, além de histórico e revisão de vocabulário offline em **Room (SQLite)**.

Projetado e validado com restrições estritas de memória para dispositivos de entrada (**Motorola Moto E20 — Unisoc T606, 2 GB de RAM, Android 11 Go Edition / API 30**).

---

## Funcionalidades

- **Assistente Flutuante Nativo (`WindowManager` + `ForegroundService`):**
  - Bolha flutuante arrastável (`Aa`) com encaixe automático nas bordas laterais.
  - Painel expandido construído com **XML + ViewBinding** (sem Jetpack Compose no `WindowManager`, eliminando overhead de recomposição sobre outros apps).
  - Notificação persistente silenciosa com ação **Encerrar** direta.
- **Captura de Região e OCR Offline:**
  - Seleção de retângulo em tela cheia sobre qualquer leitor de mangá (`RegionSelectionView`, sem `saveLayer`).
  - Captura de frame único via `MediaProjection` + `ImageReader`, correção de `rowStride` da GPU, recorte imediato e `.recycle()` garantido do `Bitmap` de tela cheia antes do OCR.
  - Extração offline com **Google ML Kit Text Recognition v2** (*bundled*) e normalização de quebras de linha dentro do mesmo balão de fala (`MangaTextNormalizer`).
- **Tutor Pedagógico A1–A2 (Firebase AI Logic + App Check):**
  - **Understand:** explica exclusivamente em inglês simples (A1–A2), sem traduzir automaticamente para português.
  - **Translate:** tradução natural para português brasileiro preservando o tom do diálogo.
  - **Learn:** mini-aula com vocabulário útil, 1 dica gramatical e 2 frases curtas de prática.
  - **Chat contextual em memória:** perguntas de acompanhamento sobre o balão atual (limitado a 12 mensagens em memória) priorizando `gemini-3.5-flash-lite` (baixa latência) com timeout explícito e fallback automático para `gemini-3.8-flash`.
- **Persistência Offline (Room):**
  - **Histórico:** salva automaticamente cada análise realizada pela IA.
  - **Vocabulário e Revisão:** salvamento direto do painel flutuante ou do histórico, cadastro manual e **Modo Revisão (Flashcards)** com contagem de revisões e marcação de dominado.

---

## Arquitetura

Clean Architecture + MVVM com injeção de dependência manual (`AppContainer`) — sem Hilt, Retrofit, Coil ou Navigation Compose para manter o APK leve e o cold start rápido em 2 GB de RAM.

```text
app/src/main/java/com/mangaenglish/assistant/
├── AppContainer.kt               # DI manual (instanciação lazy de DB, IA e repositórios)
├── MangaEnglishApp.kt            # Inicializa Firebase, App Check e onTrimMemory
├── presentation/                 # Jetpack Compose (Material 3) + ViewModels
│   ├── MainActivity.kt
│   ├── MainAppScreen.kt          # Navegação leve de 3 abas (Início, Histórico, Vocabulário)
│   ├── capture/                  # ScreenCapturePermissionActivity (translúcida)
│   ├── home/                     # Verificação de overlay (ON_RESUME) e controle do serviço
│   ├── history/                  # Lista expansível de análises salvas
│   ├── vocabulary/               # Lista filtrável + Flashcards de revisão
│   └── theme/                    # Tema Material 3 leve
├── domain/                       # Modelos e contratos puros (ai, assistant, history, ocr, permission, vocabulary)
├── data/                         # Room (MangaAssistantDatabase, Entities, DAOs) e adapters Android
├── service/                      # FloatingAssistantService, OverlayWindowController, ScreenCapturer
├── ocr/                          # MlKitOcrEngine e MangaTextNormalizer
└── ai/                           # FirebaseMangaAiTutor e MangaPromptBuilder
```

---

## Stack Tecnológica

- **Linguagem:** Kotlin `2.0.21` (Coroutines + StateFlow)
- **SDK:** `minSdk = 30` (Android 11) | `compileSdk = 35` | `targetSdk = 35`
- **UI Principal:** Jetpack Compose (Material 3, Compose BoM `2024.12.01`)
- **Overlay:** Views nativas XML + ViewBinding + `WindowManager`
- **OCR:** Google ML Kit Text Recognition v2 (`com.google.mlkit:text-recognition:16.0.1`)
- **IA:** Firebase AI Logic (`com.google.firebase:firebase-ai` via Firebase BoM `34.4.0`, `GenerativeBackend.googleAI()`) + Firebase App Check (`debug` em debug / `playintegrity` em release)
- **Banco Local:** Room `2.6.1` + KSP `2.0.21-1.0.28`
- **Build:** Gradle `8.9` (Kotlin DSL + `gradle/libs.versions.toml`), AGP `8.7.3`

---

## Configuração do Ambiente

### 1. Pré-requisitos
- Android Studio atualizado (JDK 17+ embutido) e Android SDK Platform 35.
- Dispositivo físico ou emulador com Android 11+ (API 30+).
- **Caminho no Windows:** mantenha o projeto em um diretório sem caracteres acentuados e fora do OneDrive (ex.: `C:\Dev\MangaEnglishAssistant`).

### 2. Configurar Firebase AI Logic e App Check
1. Crie um projeto no [Firebase Console](https://console.firebase.google.com/) e registre o app Android com o pacote **`com.mangaenglish.assistant`**.
2. Baixe o arquivo `google-services.json` e coloque em `app/google-services.json` *(veja a estrutura de referência em `app/google-services.json.example`; o arquivo real é ignorado pelo `.gitignore` — nunca versione credenciais)*.
3. Em **Build → AI Logic**, ative o provedor **Gemini Developer API** (disponível no plano gratuito Spark).
4. **Debug Token do App Check (apenas para builds `debug`):**
   - Rode o app em debug, filtre o Logcat por `debug secret` e copie o UUID exibido.
   - No Firebase Console, vá em **Build → App Check → Apps → `⋮` no Manga English Assistant → Gerenciar tokens de depuração** e cadastre o UUID.

### 3. Permissão de Sobreposição no Motorola Moto E20 (Android 11 Go Edition)
Dispositivos **Android Go** (`isLowRamDevice = true`) bloqueiam o botão de *"Sobrepor a outros apps"* na tela de Configurações do sistema. Para liberar no seu Moto E20 via Depuração USB:

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" shell appops set com.mangaenglish.assistant SYSTEM_ALERT_WINDOW allow
```

Para verificar:
```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" shell appops get com.mangaenglish.assistant SYSTEM_ALERT_WINDOW
```

---

## Compilação e Testes

```powershell
# Rodar testes unitários (normalização OCR + prompts pedagógicos A1-A2)
.\gradlew.bat testDebugUnitTest

# Compilar APK de debug
.\gradlew.bat assembleDebug

# Compilar APK de release (com R8 minification + resource shrinking)
.\gradlew.bat assembleRelease
```

Instalar no Moto E20 via ADB:
```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

---

## Profiling de RAM no Moto E20 (~2 GB RAM)

Para medir o consumo real de memória em cada etapa de uso no dispositivo físico conectado via USB:

```powershell
# Medir consumo total (TOTAL PSS, Java Heap, Native Heap e Graphics)
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" shell dumpsys meminfo com.mangaenglish.assistant
```

### Roteiro recomendado de medição
1. **Baseline (Tela inicial):** abra o app sem iniciar a bolha e rode `dumpsys meminfo`.
2. **Bolha ativa sobre leitor de mangá:** inicie o assistente, minimize o app principal e abra um leitor de mangá; meça novamente (a UI principal sai de cena e restam apenas as Views XML leves no `WindowManager`).
3. **Pico durante captura + OCR:** execute 3 capturas consecutivas de balões de fala e confirme que o **Native Heap / Graphics** estabiliza sem crescimento cumulativo (validando `.recycle()` imediato do `Bitmap` de tela cheia e do recorte).
4. **Simular pressão de RAM (`onTrimMemory`):** force um trim de memória via ADB para validar a liberação automática do `MlKitOcrEngine`:
   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" shell am send-trim-memory com.mangaenglish.assistant RUNNING_LOW
   ```
   Confirme no Logcat (`FloatingAssistantSvc`) a mensagem `MlKitOcrEngine liberado para economizar RAM` e verifique a queda imediata do **TOTAL PSS** com `dumpsys meminfo`.

---

## Práticas de Memória e Segurança Adotadas

- Todo `Bitmap` de tela cheia capturado via `ImageReader` é recortado e liberado com `.recycle()` dentro de `finally` antes de ser enviado ao ML Kit, com limite máximo de `1280px` no recorte.
- `MlKitOcrEngine`, `MangaAssistantDatabase` e `FirebaseMangaAiTutor` são inicializados sob demanda (`by lazy`) e liberados em `onTrimMemory` / `onDestroy`.
- Nenhum `Context` de `Activity` ou referência estática de `View` é armazenado; todos os listeners do `WindowManager` são limpos em `OverlayWindowController.detachAll()`.
- Nenhuma chave de API ou `google-services.json` é versionada no repositório.
