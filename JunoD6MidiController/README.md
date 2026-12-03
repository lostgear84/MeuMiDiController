# LiveStage — Multi-Keyboard MIDI Stage Controller

Controlador MIDI profissional para Android projetado para músicos que tocam ao vivo. Permite selecionar o modelo do teclado sintetizador/workstation, gerenciar cenas/timbres, acionar presets multiparts em tempo real, organizar setlists e controlar trocas com os pés via pedal Bluetooth.

## Teclados Compatíveis na Tela Inicial

* **JUNO-D (D6 / D7 / D8):** User Scenes (MSB 85 / Canal 16), leitura automática da Scene atual via SysEx e controle individual de Parts (1 a 8).
* **FANTOM / FANTOM EX & FANTOM-0 (ZEN-Core):** Seleção de Scenes (MSB 85 / LSB 0 / Canal 16) + controle de Zones 1 a 8.
* **JUPITER-X / JUPITER-Xm (ZEN-Core):** Seleção de Scenes (MSB 85 / LSB 0 / Canal 16) + controle de Parts 1 a 5.
* **JUPITER-80 / JUPITER-50:** Seleção de Registrations (MSB 85 / LSB 0 / Canal 16).
* **Roland XPS-60 (ZEN-Core) & XPS-10 / XPS-30:** User Scenes / Performances (MSB 85 / LSB 0 / Canal 16).
* **Roland GO:KEYS (3 / 5 / 61K):** Seleção de Scenes / Tones (MSB 85 / LSB 0 / Canal 16).
* **JUNO-DS (61 / 76 / 88):** Performance Mode (MSB 85 / LSB 0 / Canal 16).
* **Yamaha MODX / MONTAGE:** Live Sets / Performances (MSB 63 / LSB 0 / Canal 1).
* **Korg KROME / KROSS / Nautilus:** Combis / Programs (MSB 0 / LSB 0 / Canal 1).
* **Nord Stage / Electro & Generic MIDI:** Program Change direto (Canal 1).

## Recursos de Palco

* **USB-MIDI e Bluetooth MIDI (BLE)** com reconexão automática.
* **Modo Performance** com pads grandes de alto contraste, tela sempre acesa e Auto Preset 1.
* **Pedal Bluetooth Cube Turner (2 Pedais)** com Modos A/B e calibração rápida.
* **Playlists (Setlists) e Backup JSON** portátil entre aparelhos.
* **Temas e Idioma:** Tema Claro, Tema Escuro e Português / English na tela inicial.

## Compilação e Instalação

    ./gradlew assembleDebug
    adb push app/build/outputs/apk/debug/app-debug.apk /storage/emulated/0/Download/LiveStage.apk
