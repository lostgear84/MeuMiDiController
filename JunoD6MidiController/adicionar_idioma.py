import pathlib, shutil, sys

arquivos = list(pathlib.Path('.').rglob('MainActivity.java'))
if not arquivos:
    print("ERRO: MainActivity.java nao encontrado. Abra a pasta do projeto no VS Code.")
    sys.exit(1)

alvo = arquivos[0]
backup = alvo.with_name("MainActivity.java.bak_idioma")
shutil.copy2(alvo, backup)
codigo = alvo.read_text(encoding="utf-8")

substituicoes = [
    (
        "1. Chave de preferencia e estado do idioma",
        """    private static final String KEY_BANKS_JSON = "banks_json";
    private static final String KEY_SELECTED_THEME = "selected_theme";""",
        """    private static final String KEY_BANKS_JSON = "banks_json";
    private static final String KEY_SELECTED_THEME = "selected_theme";
    private static final String KEY_ENGLISH_MODE = "english_mode";"""
    ),
    (
        "2. Variavel englishMode e funcao de traducao tr()",
        """    private int selectedTheme = THEME_STANDARD_WHITE;
    private boolean performanceMode = false;""",
        """    private int selectedTheme = THEME_STANDARD_WHITE;
    private boolean englishMode = false;
    private boolean performanceMode = false;

    private String tr(String pt, String en) {
        return englishMode ? en : pt;
    }"""
    ),
    (
        "3. Carregar e salvar preferencia de idioma",
        """        selectedTheme = preferences.getInt(
            KEY_SELECTED_THEME,
            THEME_STANDARD_WHITE
        );

        if (selectedTheme != THEME_STANDARD_WHITE
            && selectedTheme != THEME_STANDARD_DARK) {
            selectedTheme = THEME_STANDARD_WHITE;
        }
    }

    private void saveSelectedTheme() {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_SELECTED_THEME, selectedTheme)
                .apply();
    }""",
        """        selectedTheme = preferences.getInt(
            KEY_SELECTED_THEME,
            THEME_STANDARD_WHITE
        );

        if (selectedTheme != THEME_STANDARD_WHITE
            && selectedTheme != THEME_STANDARD_DARK) {
            selectedTheme = THEME_STANDARD_WHITE;
        }

        englishMode = preferences.getBoolean(KEY_ENGLISH_MODE, false);
    }

    private void saveSelectedTheme() {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_SELECTED_THEME, selectedTheme)
                .putBoolean(KEY_ENGLISH_MODE, englishMode)
                .apply();
    }

    private void toggleEnglishMode() {
        englishMode = !englishMode;
        saveSelectedTheme();

        if (performanceMode) {
            buildPerformanceScreen();
        } else if (setlistMode) {
            buildSetlistScreen();
        } else {
            buildMainScreen();
        }
    }"""
    ),
    (
        "4. Botao ENGLISH na barra superior",
        """    private void addThemeSelector(LinearLayout parent) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 0, 0, dp(12));

        Button white = createThemeButton(
            "STANDARD WHITE",
            THEME_STANDARD_WHITE
        );

        Button dark = createThemeButton(
            "STANDARD DARK",
            THEME_STANDARD_DARK
        );

        white.setOnClickListener(
            v -> selectTheme(THEME_STANDARD_WHITE)
        );

        dark.setOnClickListener(
            v -> selectTheme(THEME_STANDARD_DARK)
        );

        row.addView(
            white,
            new LinearLayout.LayoutParams(0, dp(34), 1)
        );

        row.addView(
            dark,
            marginParams(
                0,
                dp(34),
                dp(8),
                0,
                0,
                0,
                1
            )
        );

        parent.addView(row);
    }

    private Button createThemeButton(String text, int themeId) {
        boolean active = selectedTheme == themeId;
        Button button = new Button(this);

        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(10);""",
        """    private void addThemeSelector(LinearLayout parent) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 0, 0, dp(12));

        Button white = createThemeButton(
            "STANDARD WHITE",
            THEME_STANDARD_WHITE
        );

        Button dark = createThemeButton(
            "STANDARD DARK",
            THEME_STANDARD_DARK
        );

        Button english = createToggleButton("ENGLISH", englishMode);

        white.setOnClickListener(
            v -> selectTheme(THEME_STANDARD_WHITE)
        );

        dark.setOnClickListener(
            v -> selectTheme(THEME_STANDARD_DARK)
        );

        english.setOnClickListener(
            v -> toggleEnglishMode()
        );

        row.addView(
            white,
            new LinearLayout.LayoutParams(0, dp(34), 1)
        );

        row.addView(
            dark,
            marginParams(0, dp(34), dp(6), 0, 0, 0, 1)
        );

        row.addView(
            english,
            marginParams(0, dp(34), dp(6), 0, 0, 0, 1)
        );

        parent.addView(row);
    }

    private Button createToggleButton(String text, boolean active) {
        Button button = new Button(this);

        button.setText(text);
        button.setAllCaps(false);
        button.setSingleLine(true);
        button.setTextSize(9);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER);
        button.setLetterSpacing(0.03f);
        button.setPadding(dp(4), 0, dp(4), 0);

        int accent = getThemeAccent(selectedTheme);
        int bright = getThemeAccentBright(selectedTheme);
        int dark = getThemeAccentDark(selectedTheme);

        if (active) {
            button.setTextColor(getThemeTextDark(selectedTheme));
            button.setBackground(createRaisedBackground(accent, bright, dark, 16));
            applyDarkTextShadow(button);
            applyButtonElevation(button, 4);
        } else {
            button.setTextColor(accent);
            button.setBackground(createDarkRaisedBackground(
                    palette.panelBackground,
                    dark,
                    accent,
                    16
            ));
            applyGlow(button, accent, 1.2f, 100);
            applyButtonElevation(button, 2);
        }

        return button;
    }

    private Button createThemeButton(String text, int themeId) {
        boolean active = selectedTheme == themeId;
        Button button = new Button(this);

        button.setText(text);
        button.setAllCaps(false);
        button.setSingleLine(true);
        button.setTextSize(9);"""
    ),
]

for nome, antigo, novo in substituicoes:
    if antigo not in codigo:
        print(f"AVISO: Bloco nao encontrado ({nome}).")
        shutil.copy2(backup, alvo)
        sys.exit(1)
    codigo = codigo.replace(antigo, novo, 1)
    print(f"OK: {nome}")

# Traducao de todos os textos da interface
traducoes = [
    ('"Crie ou selecione uma cena antes de entrar no modo Performance."', 'tr("Crie ou selecione uma cena antes de entrar no modo Performance.", "Create or select a scene before entering Performance mode.")'),
    ('"Tela de abertura"', 'tr("Tela de abertura", "Splash screen")'),
    ('"◀ ANTERIOR"', 'tr("◀ ANTERIOR", "◀ PREVIOUS")'),
    ('"PRÓXIMA ▶"', 'tr("PRÓXIMA ▶", "NEXT ▶")'),
    ('"MIDI: aguardando USB-OTG"', 'tr("MIDI: aguardando USB-OTG", "MIDI: waiting for USB-OTG")'),
    ('"← VOLTAR PARA EDIÇÃO"', 'tr("← VOLTAR PARA EDIÇÃO", "← BACK TO EDITOR")'),
    ('"SELECIONAR PLAYLIST"', 'tr("SELECIONAR PLAYLIST", "SELECT PLAYLIST")'),
    ('"✏ EDITAR ESTA PLAYLIST"', 'tr("✏ EDITAR ESTA PLAYLIST", "✏ EDIT THIS PLAYLIST")'),
    ('"Selecione uma playlist primeiro."', 'tr("Selecione uma playlist primeiro.", "Select a playlist first.")'),
    ('"Selecione uma playlist para ver as cenas."', 'tr("Selecione uma playlist para ver as cenas.", "Select a playlist to view scenes.")'),
    ('"▶ MODO PERFORMANCE"', 'tr("▶ MODO PERFORMANCE", "▶ PERFORMANCE MODE")'),
    ('"Adicione pelo menos uma cena à playlist."', 'tr("Adicione pelo menos uma cena à playlist.", "Add at least one scene to the playlist.")'),
    ('"A primeira cena da playlist não está disponível."', 'tr("A primeira cena da playlist não está disponível.", "The first scene in the playlist is unavailable.")'),
    ('"EDITAR PLAYLIST"', 'tr("EDITAR PLAYLIST", "EDIT PLAYLIST")'),
    ('"+ ADICIONAR CENA"', 'tr("+ ADICIONAR CENA", "+ ADD SCENE")'),
    ('"← VOLTAR PARA PLAYLIST"', 'tr("← VOLTAR PARA PLAYLIST", "← BACK TO PLAYLIST")'),
    ('"Crie pelo menos uma cena primeiro."', 'tr("Crie pelo menos uma cena primeiro.", "Create at least one scene first.")'),
    ('"ADICIONAR CENA À PLAYLIST"', 'tr("ADICIONAR CENA À PLAYLIST", "ADD SCENE TO PLAYLIST")'),
    ('"CANCELAR"', 'tr("CANCELAR", "CANCEL")'),
    ('"Cena adicionada: "', 'tr("Cena adicionada: ", "Scene added: ")'),
    ('"GERENCIE SUAS CENAS, CRIE PRESETS MULTIPARTS E ORGANIZE PLAYLISTS NO JUNO-D"', 'tr("GERENCIE SUAS CENAS, CRIE PRESETS MULTIPARTS E ORGANIZE PLAYLISTS NO JUNO-D", "MANAGE YOUR SCENES, CREATE MULTIPART PRESETS AND ORGANIZE PLAYLISTS ON JUNO-D")'),
    ('"MIDI BLUETOOTH CONECTADO."', 'tr("MIDI BLUETOOTH CONECTADO.", "BLUETOOTH MIDI CONNECTED.")'),
    ('"NENHUM DISPOSITIVO MIDI DETECTADO."', 'tr("NENHUM DISPOSITIVO MIDI DETECTADO.", "NO MIDI DEVICE DETECTED.")'),
    ('"\\nUSB-MIDI CONECTADO."', 'tr("\\nUSB-MIDI CONECTADO.", "\\nUSB-MIDI CONNECTED.")'),
    ('"ATUALIZAR DISPOSITIVOS MIDI"', 'tr("ATUALIZAR DISPOSITIVOS MIDI", "REFRESH MIDI DEVICES")'),
    ('"LER CENA ATUAL DO JUNO-D"', 'tr("LER CENA ATUAL DO JUNO-D", "READ CURRENT SCENE FROM JUNO-D")'),
    ('"MODO PERFORMANCE"', 'tr("MODO PERFORMANCE", "PERFORMANCE MODE")'),
    ('"TOQUE PARA ENTRAR NO MODO PERFORMANCE"', 'tr("TOQUE PARA ENTRAR NO MODO PERFORMANCE", "TAP TO ENTER PERFORMANCE MODE")'),
    ('"⚙ GERENCIAR PLAYLISTS"', 'tr("⚙ GERENCIAR PLAYLISTS", "⚙ MANAGE PLAYLISTS")'),
    ('"+ CRIAR PLAYLIST"', 'tr("+ CRIAR PLAYLIST", "+ CREATE PLAYLIST")'),
    ('"CENAS"', 'tr("CENAS", "SCENES")'),
    ('"ADICIONAR"', 'tr("ADICIONAR", "ADD")'),
    ('"EDITAR"', 'tr("EDITAR", "EDIT")'),
    ('"EXCLUIR"', 'tr("EXCLUIR", "DELETE")'),
    ('"+ NOVO PRESET"', 'tr("+ NOVO PRESET", "+ NEW PRESET")'),
    ('"NENHUM PRESET NESTA CENA"', 'tr("NENHUM PRESET NESTA CENA", "NO PRESETS IN THIS SCENE")'),
    ('"SEM CENA"', 'tr("SEM CENA", "NO SCENE")'),
    ('"Crie pelo menos uma Playlist primeiro."', 'tr("Crie pelo menos uma Playlist primeiro.", "Create at least one playlist first.")'),
    ('"Crie pelo menos uma playlist primeiro."', 'tr("Crie pelo menos uma playlist primeiro.", "Create at least one playlist first.")'),
    ('"Excluir Playlist"', 'tr("Excluir Playlist", "Delete Playlist")'),
    ('"Tem certeza que deseja excluir \\""', 'tr("Tem certeza que deseja excluir \\"", "Are you sure you want to delete \\"")'),
    ('"Excluir"', 'tr("Excluir", "Delete")'),
    ('"Cancelar"', 'tr("Cancelar", "Cancel")'),
    ('"NOME DA PLAYLIST"', 'tr("NOME DA PLAYLIST", "PLAYLIST NAME")'),
    ('"Ex.: Madame 19/08"', 'tr("Ex.: Madame 19/08", "e.g. Live Gig 08/19")'),
    ('"CRIAR PLAYLIST"', 'tr("CRIAR PLAYLIST", "CREATE PLAYLIST")'),
    ('"CRIAR"', 'tr("CRIAR", "CREATE")'),
    ('"Informe um nome."', 'tr("Informe um nome.", "Enter a name.")'),
    ('"Playlist criada: "', 'tr("Playlist criada: ", "Playlist created: ")'),
    ('"CRIAR NOVA PLAYLIST"', 'tr("CRIAR NOVA PLAYLIST", "CREATE NEW PLAYLIST")'),
    ('"Ex.: Show The Cure"', 'tr("Ex.: Show The Cure", "e.g. The Cure Show")'),
    ('"GERENCIAR PLAYLISTS"', 'tr("GERENCIAR PLAYLISTS", "MANAGE PLAYLISTS")'),
    ('"LER CENA ATUAL?"', 'tr("LER CENA ATUAL?", "READ CURRENT SCENE?")'),
    ('"O app vai ler o nome e o MIDI da Scene atualmente "', 'tr("O app vai ler o nome e o MIDI da Scene atualmente ", "The app will read the name and MIDI info of the Scene currently ")'),
    ('+ "carregada no JUNO-D.\\n\\n"', '+ tr("carregada no JUNO-D.\\n\\n", "loaded on the JUNO-D.\\n\\n")'),
    ('+ "Nenhuma Scene, Part, timbre, preset ou "', '+ tr("Nenhuma Scene, Part, timbre, preset ou ", "No Scene, Part, tone, preset, or ")'),
    ('+ "configuração do teclado será alterado."', '+ tr("configuração do teclado será alterado.", "keyboard setting will be changed.")'),
    ('"LER"', 'tr("LER", "READ")'),
    ('"Conecte o cabo USB-MIDI ou o Bluetooth antes de ler a Scene."', 'tr("Conecte o cabo USB-MIDI ou o Bluetooth antes de ler a Scene.", "Connect the USB-MIDI cable or Bluetooth before reading the Scene.")'),
    ('"O JUNO-D não respondeu ao pedido de nome da Scene.\\n"', 'tr("O JUNO-D não respondeu ao pedido de nome da Scene.\\n", "JUNO-D did not respond to the Scene name request.\\n")'),
    ('+ "Verifique a conexão USB-MIDI e se Rx Exclusive "', '+ tr("Verifique a conexão USB-MIDI e se Rx Exclusive ", "Check the USB-MIDI connection and make sure Rx Exclusive ")'),
    ('+ "está ligado no teclado."', '+ tr("está ligado no teclado.", "is ON on the keyboard.")'),
    ('"Lendo Scene atual do JUNO-D..."', 'tr("Lendo Scene atual do JUNO-D...", "Reading current Scene from JUNO-D...")'),
    ('"Falha ao consultar o JUNO-D. A conexão MIDI será reaberta."', 'tr("Falha ao consultar o JUNO-D. A conexão MIDI será reaberta.", "Failed to query JUNO-D. MIDI connection will be reopened.")'),
    ('"A conexão MIDI foi perdida durante a leitura."', 'tr("A conexão MIDI foi perdida durante a leitura.", "MIDI connection was lost during reading.")'),
    ('"O JUNO-D respondeu ao nome, mas não respondeu ao MIDI da Scene atual."', 'tr("O JUNO-D respondeu ao nome, mas não respondeu ao MIDI da Scene atual.", "JUNO-D responded with the name, but not the MIDI info of the current Scene.")'),
    ('"Falha ao ler o MIDI da Scene. A conexão será reaberta."', 'tr("Falha ao ler o MIDI da Scene. A conexão será reaberta.", "Failed to read Scene MIDI. Connection will be reopened.")'),
    ('"Permissões Bluetooth são necessárias."', 'tr("Permissões Bluetooth são necessárias.", "Bluetooth permissions are required.")'),
    ('"MIDI não suportado neste aparelho."', 'tr("MIDI não suportado neste aparelho.", "MIDI is not supported on this device.")'),
    ('"Bluetooth não disponível."', 'tr("Bluetooth não disponível.", "Bluetooth is not available.")'),
    ('"Ative o Bluetooth."', 'tr("Ative o Bluetooth.", "Turn on Bluetooth.")'),
    ('"MidiPortA não encontrado. Conecte pelo MIDI BLE Connect."', 'tr("MidiPortA não encontrado. Conecte pelo MIDI BLE Connect.", "MidiPortA not found. Connect via MIDI BLE Connect.")'),
    ('"Não foi possível abrir o MIDI Bluetooth."', 'tr("Não foi possível abrir o MIDI Bluetooth.", "Could not open Bluetooth MIDI.")'),
    ('"MIDI Bluetooth conectado."', 'tr("MIDI Bluetooth conectado.", "Bluetooth MIDI connected.")'),
    ('"MIDI BLUETOOTH CONECTADO"', 'tr("MIDI BLUETOOTH CONECTADO", "BLUETOOTH MIDI CONNECTED")'),
    ('"USB desconectado. Usando MIDI Bluetooth."', 'tr("USB desconectado. Usando MIDI Bluetooth.", "USB disconnected. Using Bluetooth MIDI.")'),
    ('"Nenhum dispositivo MIDI USB ou Bluetooth detectado."', 'tr("Nenhum dispositivo MIDI USB ou Bluetooth detectado.", "No USB or Bluetooth MIDI device detected.")'),
    ('"\\nUSB-MIDI detectado."', 'tr("\\nUSB-MIDI detectado.", "\\nUSB-MIDI detected.")'),
    ('"Não foi possível abrir o dispositivo MIDI."', 'tr("Não foi possível abrir o dispositivo MIDI.", "Could not open MIDI device.")'),
    ('"\\nMIDI conectado."', 'tr("\\nMIDI conectado.", "\\nMIDI connected.")'),
    ('"Dispositivo MIDI sem porta de envio disponível."', 'tr("Dispositivo MIDI sem porta de envio disponível.", "MIDI device has no output port available.")'),
    ('"Scene sem nome"', 'tr("Scene sem nome", "Unnamed Scene")'),
    ('"CENA ATUAL DO JUNO-D"', 'tr("CENA ATUAL DO JUNO-D", "CURRENT JUNO-D SCENE")'),
    ('"Nome lido do teclado:\\n\\n"', 'tr("Nome lido do teclado:\\n\\n", "Name read from keyboard:\\n\\n")'),
    ('"MIDI detectado:\\n"', 'tr("MIDI detectado:\\n", "Detected MIDI:\\n")'),
    ('"Você pode adicionar esta Scene ao app. Os presets começarão vazios."', 'tr("Você pode adicionar esta Scene ao app. Os presets começarão vazios.", "You can add this Scene to the app. Presets will start empty.")'),
    ('"A Scene atual não pertence ao banco USER. Você ainda pode adicioná-la, mas o campo MIDI será iniciado em 1 para revisão."', 'tr("A Scene atual não pertence ao banco USER. Você ainda pode adicioná-la, mas o campo MIDI será iniciado em 1 para revisão.", "Current Scene is not in the USER bank. You can still add it, with MIDI defaulted to 1 for review.")'),
    ('"ADICIONAR AO APP"', 'tr("ADICIONAR AO APP", "ADD TO APP")'),
    ('"O nome e o MIDI foram lidos da Scene atualmente carregada no JUNO-D. "', 'tr("O nome e o MIDI foram lidos da Scene atualmente carregada no JUNO-D. ", "The name and MIDI info were read from the Scene currently loaded on the JUNO-D. ")'),
    ('+ "Você pode editar os dois campos antes de salvar."', '+ tr("Você pode editar os dois campos antes de salvar.", "You can edit both fields before saving.")'),
    ('"NOME DA CENA"', 'tr("NOME DA CENA", "SCENE NAME")'),
    ('"Nome da cena"', 'tr("Nome da cena", "Scene name")'),
    ('"ADICIONAR CENA AO APP"', 'tr("ADICIONAR CENA AO APP", "ADD SCENE TO APP")'),
    ('"SALVAR"', 'tr("SALVAR", "SAVE")'),
    ('"Informe um número entre 1 e 128."', 'tr("Informe um número entre 1 e 128.", "Enter a number between 1 and 128.")'),
    ('"Cena adicionada ao app: "', 'tr("Cena adicionada ao app: ", "Scene added to app: ")'),
    ('"NOVA CENA"', 'tr("NOVA CENA", "NEW SCENE")'),
    ('"Selecione uma cena para editar."', 'tr("Selecione uma cena para editar.", "Select a scene to edit.")'),
    ('"EDITAR CENA"', 'tr("EDITAR CENA", "EDIT SCENE")'),
    ('"Cena atualizada."', 'tr("Cena atualizada.", "Scene updated.")'),
    ('"EXCLUIR CENA?"', 'tr("EXCLUIR CENA?", "DELETE SCENE?")'),
    ('"A cena e seus presets serão apagados."', 'tr("A cena e seus presets serão apagados.", "The scene and its presets will be deleted.")'),
    ('"EXCLUIR PRESET?"', 'tr("EXCLUIR PRESET?", "DELETE PRESET?")'),
    ('"O preset \\""', 'tr("O preset \\"", "The preset \\"")'),
    ('"\\" será apagado desta cena."', 'tr("\\" será apagado desta cena.", "\\" will be deleted from this scene.")'),
    ('"Preset excluído."', 'tr("Preset excluído.", "Preset deleted.")'),
    ('"Nome do preset"', 'tr("Nome do preset", "Preset name")'),
    ('"NOME DO PRESET"', 'tr("NOME DO PRESET", "PRESET NAME")'),
    ('"PARTS ATIVAS"', 'tr("PARTS ATIVAS", "ACTIVE PARTS")'),
    ('"EDITAR PRESET"', 'tr("EDITAR PRESET", "EDIT PRESET")'),
    ('"NOVO PRESET"', 'tr("NOVO PRESET", "NEW PRESET")'),
    ('"Cena inválida no app: "', 'tr("Cena inválida no app: ", "Invalid scene in app: ")'),
    ('"MIDI desconectado. Conecte o cabo USB ou o Bluetooth."', 'tr("MIDI desconectado. Conecte o cabo USB ou o Bluetooth.", "MIDI disconnected. Connect USB cable or Bluetooth.")'),
    ('"Enviado USER "', 'tr("Enviado USER ", "Sent USER ")'),
    ('" para "', 'tr(" para ", " to ")'),
    ('"Conexão MIDI caiu e está sendo reaberta. Troque a cena novamente em 1 segundo."', 'tr("Conexão MIDI caiu e está sendo reaberta. Troque a cena novamente em 1 segundo.", "MIDI connection dropped and is reopening. Switch scene again in 1 second.")'),
    ('"Dispositivo desconhecido"', 'tr("Dispositivo desconhecido", "Unknown device")'),
    ('"Dispositivo MIDI #"', 'tr("Dispositivo MIDI #", "MIDI Device #")'),
    ('"Nenhuma cena criada"', 'tr("Nenhuma cena criada", "No scenes created")'),
    ('"Crie uma cena para começar."', 'tr("Crie uma cena para começar.", "Create a scene to start.")'),
    ('"NENHUM PRESET CRIADO"', 'tr("NENHUM PRESET CRIADO", "NO PRESETS CREATED")'),
    ('"APLICAR"', 'tr("APLICAR", "APPLY")'),
    ('"MIDI reconectando. Toque em APLICAR novamente em 1 segundo."', 'tr("MIDI reconectando. Toque em APLICAR novamente em 1 segundo.", "MIDI reconnecting. Tap APPLY again in 1 second.")'),
    ('"A conexão MIDI mudou durante o envio do preset."', 'tr("A conexão MIDI mudou durante o envio do preset.", "MIDI connection changed while sending preset.")'),
    ('"Falha ao enviar a Part "', 'tr("Falha ao enviar a Part ", "Failed to send Part ")'),
    ('+ ". Aplicação do preset interrompida."', '+ tr(". Aplicação do preset interrompida.", ". Preset apply aborted.")'),
    ('"Comandos do preset enviados: "', 'tr("Comandos do preset enviados: ", "Preset commands sent: ")'),
    ('"Cena sem nome"', 'tr("Scene sem nome", "Unnamed Scene")'),
    ('"Preset sem nome"', 'tr("Preset sem nome", "Unnamed Preset")'),
    ('"Playlist sem nome"', 'tr("Playlist sem nome", "Unnamed Playlist")'),
]

total = 0
for original, traduzido in traducoes:
    if original in codigo:
        codigo = codigo.replace(original, traduzido)
        total += 1

alvo.write_text(codigo, encoding="utf-8")
print(f"OK: {total} textos traduziveis atualizados em {alvo}")
