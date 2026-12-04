import subprocess, pathlib, re

midi_rel = "app/src/main/java/com/erickwmiguel/livestage/junod/MidiService.java"
main_rel = "app/src/main/java/com/erickwmiguel/livestage/junod/MainActivity.java"

# 1. Pega o primeiro commit exato onde MidiService.java foi criado
commits = subprocess.check_output(
    ["git", "log", "--reverse", "--format=%H", "--", midi_rel], text=True
).splitlines()
if not commits:
    raise RuntimeError("Historico do MidiService.java nao encontrado no Git.")

first_commit = commits[0].strip()
print("Commit original encontrado:", first_commit)

orig_midi = subprocess.check_output(["git", "show", f"{first_commit}:{midi_rel}"], text=True)

# 2. Mantem a logica MIDI original 100% intacta e adiciona apenas o perfil de teclado (canal/MSB/LSB)
orig_midi = orig_midi.replace(
    "private StatusListener statusListener;",
    "private StatusListener statusListener;\n"
    "    private Models.KeyboardProfile keyboardProfile = Models.getSupportedKeyboards().get(0);\n"
    "    public void setKeyboardProfile(Models.KeyboardProfile p) { if (p != null) this.keyboardProfile = p; }\n"
    "    public Models.KeyboardProfile getKeyboardProfile() { return keyboardProfile; }"
)

orig_midi = re.sub(
    r"\(byte\)\s*0xBF,\s*\(byte\)\s*0,\s*\(byte\)\s*USER_SCENE_BANK_MSB,\s*"
    r"\(byte\)\s*0xBF,\s*\(byte\)\s*32,\s*\(byte\)\s*USER_SCENE_BANK_LSB,\s*\(byte\)\s*0xCF,",
    "(byte) (0xB0 | (keyboardProfile.midiChannel & 0x0F)), (byte) 0, (byte) (keyboardProfile.bankMsb & 0x7F),\n"
    "                (byte) (0xB0 | (keyboardProfile.midiChannel & 0x0F)), (byte) 32, (byte) (keyboardProfile.bankLsb & 0x7F),\n"
    "                (byte) (0xC0 | (keyboardProfile.midiChannel & 0x0F)),",
    orig_midi
)

# 3. Garante compatibilidade com chamadas existentes no MainActivity sem alterar o motor MIDI
compat_methods = """
    public boolean isBluetoothConnected() { return false; }
    public void autoConnectBluetooth(String addr) { refreshUsbDevices(); openUsbDeviceIfNeeded(); }
    public void stopBleMidiScan() {}
    public void closeBluetoothMidi() {}
    public java.util.List<android.media.midi.MidiDeviceInfo> getAvailableMidiPorts() { return new java.util.ArrayList<>(); }
    public void selectMidiPort(android.media.midi.MidiDeviceInfo info) {}
    public String getDeviceDisplayLabel(android.media.midi.MidiDeviceInfo info) { return info != null ? String.valueOf(info.getId()) : ""; }
}
"""
last_brace = orig_midi.rfind("}")
orig_midi = orig_midi[:last_brace] + compat_methods

# 4. Esconde o botao Bluetooth MIDI no MainActivity.java
main_txt = pathlib.Path(main_rel).read_text(encoding="utf-8")
main_txt = main_txt.replace("btnBluetoothMidi.setVisibility(View.VISIBLE);", "btnBluetoothMidi.setVisibility(View.GONE);")
main_txt = re.sub(
    r"(btnBluetoothMidi\s*=\s*findViewById\(R\.id\.btnBluetoothMidi\);)",
    r"\1 if (btnBluetoothMidi != null) btnBluetoothMidi.setVisibility(android.view.View.GONE);",
    main_txt
)

# 5. Valida se todos os metodos chamados em midiService.* existem no MidiService restaurado
called = set(re.findall(r"midiService\.([a-zA-Z0-9_]+)\s*\(", main_txt))
missing = [m for m in called if re.search(rf"\b{m}\s*\(", orig_midi) is None]
if missing:
    raise RuntimeError(f"Metodos faltando antes de compilar: {missing}")

pathlib.Path(midi_rel).write_text(orig_midi, encoding="utf-8")
pathlib.Path(main_rel).write_text(main_txt, encoding="utf-8")
print("Validacao OK. Metodos verificados:", sorted(called))
