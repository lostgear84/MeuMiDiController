import pathlib

p = pathlib.Path("app/src/main/java/com/erickwmiguel/livestage/junod/MidiService.java")
txt = p.read_text(encoding="utf-8")

old_block = """        closeMidiDevice();
        selectedMidiDeviceInfo = (preferred != null) ? preferred : ports.get(0);
        notifyStatus();"""

new_block = """        MidiDeviceInfo best = null;
        for (MidiDeviceInfo info : ports) {
            String lbl = getDeviceDisplayLabel(info).toLowerCase();
            if (lbl.contains("scope") || lbl.contains("mobileer")) continue;
            if (info.getType() == MidiDeviceInfo.TYPE_USB || info.getType() == MidiDeviceInfo.TYPE_BLUETOOTH) {
                best = info;
                break;
            }
            if (best == null && info.getInputPortCount() > 0 && info.getOutputPortCount() > 0) {
                best = info;
            }
        }
        if (best == null) best = ports.get(0);

        closeMidiDevice();
        selectedMidiDeviceInfo = best;
        notifyStatus();"""

if old_block in txt:
    txt = txt.replace(old_block, new_block)
    p.write_text(txt, encoding="utf-8")
    print("PRIORIDADE DE PORTA ATUALIZADA!")
else:
    raise RuntimeError("Bloco alvo nao encontrado em MidiService.java")
