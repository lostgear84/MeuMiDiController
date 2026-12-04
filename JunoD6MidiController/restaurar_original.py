import subprocess, pathlib

# Localiza o ultimo commit antes das alteracoes de multi-teclado
log = subprocess.check_output(["git", "log", "--oneline"], text=True).splitlines()
orig_commit = None
for line in log:
    if "seletor multi-teclado" in line:
        orig_commit = line.split()[0] + "~1"
        break

if not orig_commit:
    raise RuntimeError("Commit original nao encontrado no git log.")

midi_rel = "app/src/main/java/com/erickwmiguel/livestage/junod/MidiService.java"
main_rel = "app/src/main/java/com/erickwmiguel/livestage/junod/MainActivity.java"

# 1. Restaura o MidiService.java original e aplica apenas o perfil de canal/MSB/LSB
orig_midi = subprocess.check_output(["git", "show", f"{orig_commit}:{midi_rel}"], text=True)
orig_midi = orig_midi.replace(
    "private StatusListener statusListener;",
    "private StatusListener statusListener;\n    private Models.KeyboardProfile keyboardProfile = Models.getSupportedKeyboards().get(0);\n    public void setKeyboardProfile(Models.KeyboardProfile prof) { if (prof != null) this.keyboardProfile = prof; }"
).replace(
    "(byte) 0xBF,\n                (byte) 0,\n                (byte) USER_SCENE_BANK_MSB,\n                (byte) 0xBF,\n                (byte) 32,\n                (byte) USER_SCENE_BANK_LSB,\n                (byte) 0xCF,",
    "(byte) (0xB0 | (keyboardProfile.midiChannel & 0x0F)), (byte) 0, (byte) (keyboardProfile.bankMsb & 0x7F),\n                (byte) (0xB0 | (keyboardProfile.midiChannel & 0x0F)), (byte) 32, (byte) (keyboardProfile.bankLsb & 0x7F),\n                (byte) (0xC0 | (keyboardProfile.midiChannel & 0x0F)),"
)
pathlib.Path(midi_rel).write_text(orig_midi, encoding="utf-8")

# 2. Restaura os metodos Bluetooth originais no MainActivity.java
orig_main = subprocess.check_output(["git", "show", f"{orig_commit}:{main_rel}"], text=True)
cur_main = pathlib.Path(main_rel).read_text(encoding="utf-8")

s_orig = orig_main.find("    private void showBluetoothDeviceSelector()")
e_orig = orig_main.find("    @Override\n    public void onRequestPermissionsResult")
s_cur = cur_main.find("    private void showBluetoothDeviceSelector()")
e_cur = cur_main.find("    @Override\n    public void onRequestPermissionsResult")

if s_orig != -1 and e_orig != -1 and s_cur != -1 and e_cur != -1:
    cur_main = cur_main[:s_cur] + orig_main[s_orig:e_orig] + cur_main[e_cur:]
    pathlib.Path(main_rel).write_text(cur_main, encoding="utf-8")

print("CODIGO ORIGINAL RESTAURADO COM SUCESSO A PARTIR DE", orig_commit)
