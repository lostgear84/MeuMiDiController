# LiveStage — Multi-Keyboard MIDI Stage Controller

Controlador MIDI profissional para Android projetado para músicos que tocam ao vivo. Permite selecionar o modelo do teclado sintetizador/workstation, gerenciar cenas/timbres, acionar presets multiparts em tempo real, organizar setlists e controlar trocas com os pés via pedal Bluetooth.

## Principais Recursos

* **Seletor Multi-Teclado na Tela Inicial:**
  * **JUNO-D (D6 / D7 / D8):** Troca de *User Scenes* (MSB 85 / Canal 16), leitura automática da *Scene* atual via SysEx e controle individual de *Parts* (1 a 8) em tempo real.
  * **JUNO-DS (61 / 76 / 88):** Seleção de *Performances* (MSB 85 / LSB 0 / Canal 16).
  * **FANTOM-0 (06 / 07 / 08):** Seleção de *Scenes* (MSB 85 / LSB 0 / Canal 16).
  * **Yamaha MODX / MONTAGE:** Seleção de *Live Sets / Performances* (MSB 63 / LSB 0 / Canal 1).
  * **Korg KROME / KROSS / Nautilus:** Troca de *Combis / Programs* (MSB 0 / LSB 0 / Canal 1).
  * **Nord Stage / Electro:** Troca direta via *Program Change* (Canal 1).
  * **Teclado MIDI Genérico (GM / Custom):** Envio padrão de *Bank Select* + *Program Change* + volume por canal.
* **Conectividade USB-MIDI e Bluetooth MIDI (BLE):** Detecção automática de USB OTG e adaptadores Bluetooth sem fio com reconexão automática.
* **Modo Performance para Palco:** Pads grandes de alto contraste, tela sempre acesa (`FLAG_KEEP_SCREEN_ON`) e **Auto Preset 1**.
* **Pedal Bluetooth Cube Turner (2 Pedais):** Modos A e B com troca de presets e músicas pelos pés + calibração rápida.
* **Playlists e Backup JSON:** Organização de setlists e exportação/importação de backup completo em `.json`.
* **Temas e Idioma:** Alternância entre **Standard White**, **Standard Dark** e **Português / English** na tela inicial.

## Compilação e Instalação

```bash
./gradlew assembleDebug
adb push app/build/outputs/apk/debug/app-debug.apk /storage/emulated/0/Download/LiveStage.apk
```
