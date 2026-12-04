package com.erickwmiguel.livestage.junod;

import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.media.midi.MidiDevice;
import android.media.midi.MidiDeviceInfo;
import android.media.midi.MidiInputPort;
import android.media.midi.MidiManager;
import android.media.midi.MidiOutputPort;
import android.media.midi.MidiReceiver;
import android.os.Handler;
import android.os.Looper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;

public class MidiService {

    public interface StatusListener {
        void onMidiStatusChanged(String textPt, String textEn, boolean connected);
        void onToastMessage(String msgPt, String msgEn, boolean longDuration);
    }

    public interface SceneReadListener {
        void onSceneReadSuccess(String sceneName, int bankMsb, int bankLsb, int programChange);
        void onSceneReadError(String msgPt, String msgEn);
    }

    public interface PresetApplyListener {
        void onPresetApplied(String presetName);
        void onPresetError(String msgPt, String msgEn);
    }

    private static final int ROLAND_DEVICE_ID = 0x10;
    private static final int ROLAND_MODEL_ID_1 = 0x01;
    private static final int ROLAND_MODEL_ID_2 = 0x05;
    private static final int ROLAND_MODEL_ID_3 = 0x0A;
    private static final int ROLAND_COMMAND_RQ1 = 0x11;
    private static final int ROLAND_COMMAND_DT1 = 0x12;

    private static final int SCENE_NAME_LENGTH = 16;
    public static final int USER_SCENE_BANK_MSB = 85;
    public static final int USER_SCENE_BANK_LSB = 0;
    private static final long PART_SEND_INTERVAL_MS = 12L;

    private final Context context;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final MidiManager midiManager;
    private StatusListener statusListener;
    private Models.KeyboardProfile keyboardProfile = Models.getSupportedKeyboards().get(0);

    private MidiDeviceInfo selectedUsbDeviceInfo;
    private MidiDevice usbMidiDevice;
    private MidiInputPort usbMidiInputPort;
    private MidiOutputPort usbMidiOutputPort;
    private MidiReceiver usbMidiReceiver;

    private boolean isOpeningDevice = false;
    private int openGeneration = 0;

    private boolean waitingForSceneName = false;
    private Runnable sceneNameTimeout;
    private boolean waitingForSceneMidi = false;
    private Runnable sceneMidiTimeout;
    private SceneReadListener activeSceneReadListener;
    private String pendingSceneName;

    private final ByteArrayOutputStream sysExBuffer = new ByteArrayOutputStream();
    private final Object midiSysExLock = new Object();
    private byte[] lastProcessedSysEx = null;
    private long lastProcessedSysExTime = 0L;

    private final MidiManager.DeviceCallback usbDeviceCallback = new MidiManager.DeviceCallback() {
        @Override
        public void onDeviceAdded(MidiDeviceInfo device) {
            if (device.getType() == MidiDeviceInfo.TYPE_USB || device.getType() == MidiDeviceInfo.TYPE_BLUETOOTH) {
                mainHandler.post(() -> refreshUsbDevices());
            }
        }

        @Override
        public void onDeviceRemoved(MidiDeviceInfo device) {
            if (selectedUsbDeviceInfo != null && selectedUsbDeviceInfo.getId() == device.getId()) {
                mainHandler.post(() -> {
                    closeUsbDevice();
                    selectedUsbDeviceInfo = null;
                    refreshUsbDevices();
                });
            }
        }
    };

    public MidiService(Context context) {
        this.context = context.getApplicationContext();
        this.midiManager = (MidiManager) this.context.getSystemService(Context.MIDI_SERVICE);
    }

    public void setKeyboardProfile(Models.KeyboardProfile p) {
        if (p != null) this.keyboardProfile = p;
    }

    public Models.KeyboardProfile getKeyboardProfile() {
        return keyboardProfile;
    }

    public void setStatusListener(StatusListener listener) {
        this.statusListener = listener;
    }

    public void start() {
        if (midiManager != null) {
            midiManager.registerDeviceCallback(usbDeviceCallback, mainHandler);
        }
        refreshUsbDevices();
    }

    public void stop() {
        if (midiManager != null) {
            midiManager.unregisterDeviceCallback(usbDeviceCallback);
        }
        cancelSceneRead();
        closeUsbDevice();
    }

    public boolean isBluetoothConnected() {
        return usbMidiInputPort != null && selectedUsbDeviceInfo != null
                && selectedUsbDeviceInfo.getType() == MidiDeviceInfo.TYPE_BLUETOOTH;
    }

    public MidiInputPort getActiveInputPort() {
        return usbMidiInputPort;
    }

    public String getCurrentStatusText(boolean english) {
        if (usbMidiInputPort != null && selectedUsbDeviceInfo != null) {
            String name = getDeviceName(selectedUsbDeviceInfo);
            return english ? (name + "\nMIDI CONNECTED") : (name + "\nMIDI CONECTADO");
        }
        if (selectedUsbDeviceInfo != null) {
            String name = getDeviceName(selectedUsbDeviceInfo);
            return english ? (name + "\nMIDI DETECTED") : (name + "\nMIDI DETECTADO");
        }
        return english
                ? "NO BLEMIDI OR USB PORT DETECTED"
                : "NENHUMA PORTA BLEMIDI OU USB DETECTADA";
    }

    public boolean isAnyConnected() {
        return usbMidiInputPort != null;
    }

    private void notifyStatus() {
        if (statusListener != null) {
            statusListener.onMidiStatusChanged(
                    getCurrentStatusText(false),
                    getCurrentStatusText(true),
                    isAnyConnected()
            );
        }
    }

    private void notifyToast(String pt, String en, boolean longDur) {
        if (statusListener != null) {
            statusListener.onToastMessage(pt, en, longDur);
        }
    }

    public void refreshUsbDevices() {
        if (midiManager == null) return;
        MidiDeviceInfo[] devices = midiManager.getDevices();
        MidiDeviceInfo best = null;
        if (devices != null) {
            for (MidiDeviceInfo info : devices) {
                if (info.getInputPortCount() == 0 && info.getOutputPortCount() == 0) continue;
                String n = String.valueOf(info.getProperties().getString(MidiDeviceInfo.PROPERTY_NAME)).toLowerCase();
                if (n.contains("scope") || n.contains("mobileer")) continue;
                if (info.getType() == MidiDeviceInfo.TYPE_USB || info.getType() == MidiDeviceInfo.TYPE_BLUETOOTH) {
                    best = info;
                    break;
                }
                if (best == null && info.getInputPortCount() > 0 && info.getOutputPortCount() > 0) {
                    best = info;
                }
            }
        }

        if (best == null) {
            closeUsbDevice();
            selectedUsbDeviceInfo = null;
            notifyStatus();
            return;
        }

        if (selectedUsbDeviceInfo != null && selectedUsbDeviceInfo.getId() != best.getId()) {
            closeUsbDevice();
        }

        selectedUsbDeviceInfo = best;
        notifyStatus();
        openUsbDeviceIfNeeded();
    }

    public void openUsbDeviceIfNeeded() {
        if (usbMidiInputPort != null || isOpeningDevice) return;
        if (midiManager == null || selectedUsbDeviceInfo == null) return;

        if (usbMidiDevice != null) {
            closeUsbDevice();
        }

        isOpeningDevice = true;
        final int gen = ++openGeneration;
        final MidiDeviceInfo targetInfo = selectedUsbDeviceInfo;

        midiManager.openDevice(targetInfo, device -> {
            isOpeningDevice = false;

            if (device == null) {
                mainHandler.post(this::notifyStatus);
                return;
            }

            if (gen != openGeneration || selectedUsbDeviceInfo == null || selectedUsbDeviceInfo.getId() != targetInfo.getId()) {
                try {
                    device.close();
                } catch (IOException ignored) {
                }
                return;
            }

            usbMidiDevice = device;

            if (targetInfo.getOutputPortCount() > 0) {
                usbMidiInputPort = device.openInputPort(0);
            }

            if (targetInfo.getInputPortCount() > 0) {
                usbMidiOutputPort = device.openOutputPort(0);
                if (usbMidiOutputPort != null) {
                    usbMidiReceiver = new MidiReceiver() {
                        @Override
                        public void onSend(byte[] message, int offset, int count, long timestamp) {
                            byte[] received = new byte[count];
                            System.arraycopy(message, offset, received, 0, count);
                            handleIncomingMidiMessage(received);
                        }
                    };
                    usbMidiOutputPort.connect(usbMidiReceiver);
                }
            }

            if (usbMidiInputPort == null) {
                closeUsbDevice();
                mainHandler.post(() -> {
                    notifyStatus();
                    if (selectedUsbDeviceInfo != null) {
                        mainHandler.postDelayed(this::openUsbDeviceIfNeeded, 1000L);
                    }
                });
            } else {
                mainHandler.post(this::notifyStatus);
            }
        }, mainHandler);
    }

    public void closeUsbDevice() {
        openGeneration++;
        isOpeningDevice = false;

        if (usbMidiOutputPort != null) {
            if (usbMidiReceiver != null) {
                try { usbMidiOutputPort.disconnect(usbMidiReceiver); } catch (Exception ignored) {}
            }
            try { usbMidiOutputPort.close(); } catch (IOException ignored) {}
            usbMidiOutputPort = null;
            usbMidiReceiver = null;
        }

        if (usbMidiInputPort != null) {
            try { usbMidiInputPort.close(); } catch (IOException ignored) {}
            usbMidiInputPort = null;
        }

        if (usbMidiDevice != null) {
            try { usbMidiDevice.close(); } catch (IOException ignored) {}
            usbMidiDevice = null;
        }
    }

    public void autoConnectBluetooth(String preferredAddress) { refreshUsbDevices(); }
    public void closeBluetoothMidi() { closeUsbDevice(); }

    public void sendUserScene(int sceneNumber) {
        if (sceneNumber < 1 || sceneNumber > 128) {
            notifyToast("Cena inválida no app: " + sceneNumber, "Invalid scene in app: " + sceneNumber, true);
            return;
        }

        MidiInputPort port = getActiveInputPort();
        if (port == null) {
            refreshUsbDevices();
            notifyToast("MIDI desconectado. Conecte o adaptador no app BLEMIDI.", "MIDI disconnected. Connect adapter in BLEMIDI app.", true);
            return;
        }

        int program = sceneNumber - 1;
        int ch = keyboardProfile.midiChannel & 0x0F;
        byte[] messages = new byte[] {
                (byte) (0xB0 | ch), (byte) 0, (byte) (keyboardProfile.bankMsb & 0x7F),
                (byte) (0xB0 | ch), (byte) 32, (byte) (keyboardProfile.bankLsb & 0x7F),
                (byte) (0xC0 | ch), (byte) program
        };

        try {
            port.send(messages, 0, messages.length);
            String target = selectedUsbDeviceInfo != null ? getDeviceName(selectedUsbDeviceInfo) : "MIDI";
            notifyToast("Enviado #" + sceneNumber + " [" + keyboardProfile.shortBadge + "] → " + target, "Sent #" + sceneNumber + " [" + keyboardProfile.shortBadge + "] → " + target, false);
        } catch (IOException e) {
            closeUsbDevice();
            openUsbDeviceIfNeeded();
            notifyToast("Conexão MIDI caiu e está sendo reaberta.", "MIDI connection dropped and is reopening.", true);
        }
    }

    public void applyPreset(Models.Preset preset, PresetApplyListener listener) {
        final MidiInputPort port = getActiveInputPort();
        if (port == null) {
            refreshUsbDevices();
            if (listener != null) listener.onPresetError("MIDI reconectando. Tente novamente em 1 segundo.", "MIDI reconnecting. Try again in 1 second.");
            return;
        }

        final boolean[] states = preset.partStates.clone();
        final String presetName = preset.name;
        final boolean useJunoSysEx = keyboardProfile.rolandJunoDSysEx;

        mainHandler.post(new Runnable() {
            private int partIndex = 0;

            @Override
            public void run() {
                if (getActiveInputPort() != port) {
                    if (listener != null) listener.onPresetError("A conexão MIDI mudou durante o envio do preset.", "MIDI connection changed while sending preset.");
                    return;
                }

                int partNumber = partIndex + 1;
                byte[] message;

                if (useJunoSysEx) {
                    int addressPart = 0x20 + partNumber;
                    int value = states[partIndex] ? 0x01 : 0x00;
                    int checksum = calculateRolandChecksum(0x01, 0x00, addressPart, 0x00, value);
                    message = new byte[] {
                            (byte) 0xF0, (byte) 0x41, (byte) ROLAND_DEVICE_ID,
                            (byte) ROLAND_MODEL_ID_1, (byte) ROLAND_MODEL_ID_2, (byte) ROLAND_MODEL_ID_3,
                            (byte) ROLAND_COMMAND_DT1,
                            (byte) 0x01, (byte) 0x00, (byte) addressPart, (byte) 0x00,
                            (byte) value, (byte) checksum, (byte) 0xF7
                    };
                } else {
                    message = new byte[] { (byte) (0xB0 | (partIndex & 0x0F)), (byte) 7, (byte) (states[partIndex] ? 100 : 0) };
                }

                try {
                    port.send(message, 0, message.length);
                } catch (IOException e) {
                    if (listener != null) listener.onPresetError("Falha ao enviar a Part " + partNumber + ".", "Failed to send Part " + partNumber + ".");
                    return;
                }

                partIndex++;
                if (partIndex < 8) mainHandler.postDelayed(this, PART_SEND_INTERVAL_MS);
                else if (listener != null) listener.onPresetApplied(presetName);
            }
        });
    }

    public void requestCurrentScene(SceneReadListener listener) {
        if (!keyboardProfile.rolandJunoDSysEx) {
            if (listener != null) listener.onSceneReadError("Leitura automática disponível apenas para JUNO-D / XPS-60.", "Auto-read available only for JUNO-D / XPS-60.");
            return;
        }

        MidiInputPort port = getActiveInputPort();
        if (port == null) {
            refreshUsbDevices();
            if (listener != null) listener.onSceneReadError("Conecte o adaptador no app BLEMIDI antes de ler a Scene.", "Connect adapter in BLEMIDI app before reading Scene.");
            return;
        }

        cancelSceneRead();
        activeSceneReadListener = listener;
        waitingForSceneName = true;
        pendingSceneName = null;

        sceneNameTimeout = () -> {
            if (!waitingForSceneName) return;
            waitingForSceneName = false;
            if (activeSceneReadListener != null) activeSceneReadListener.onSceneReadError("O teclado não respondeu ao pedido de nome da Scene. Verifique Rx Exclusive.", "Keyboard did not respond to Scene name request. Check Rx Exclusive.");
        };
        mainHandler.postDelayed(sceneNameTimeout, 2500L);

        byte[] request = buildRolandRq1(0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, SCENE_NAME_LENGTH);

        try {
            port.send(request, 0, request.length);
            notifyToast("Lendo Scene atual do teclado...", "Reading current Scene from keyboard...", false);
        } catch (IOException e) {
            cancelSceneRead();
            closeUsbDevice();
            openUsbDeviceIfNeeded();
            if (listener != null) listener.onSceneReadError("Falha ao consultar o teclado. Conexão MIDI reaberta.", "Failed to query keyboard. MIDI connection reopened.");
        }
    }

    private void requestCurrentSceneMidi() {
        MidiInputPort port = getActiveInputPort();
        if (port == null) {
            if (activeSceneReadListener != null) activeSceneReadListener.onSceneReadError("A conexão MIDI foi perdida durante a leitura.", "MIDI connection lost while reading.");
            return;
        }

        waitingForSceneMidi = true;
        sceneMidiTimeout = () -> {
            if (!waitingForSceneMidi) return;
            waitingForSceneMidi = false;
            if (activeSceneReadListener != null) activeSceneReadListener.onSceneReadError("O teclado respondeu ao nome, mas não ao MIDI da Scene.", "Keyboard responded with name, but not Scene MIDI.");
        };
        mainHandler.postDelayed(sceneMidiTimeout, 2500L);

        byte[] request = buildRolandRq1(0x00, 0x10, 0x00, 0x00, 0x00, 0x00, 0x00, 0x03);

        try {
            port.send(request, 0, request.length);
        } catch (IOException e) {
            cancelSceneRead();
            if (activeSceneReadListener != null) activeSceneReadListener.onSceneReadError("Falha ao ler o MIDI da Scene.", "Failed to read Scene MIDI.");
        }
    }

    public void cancelSceneRead() {
        waitingForSceneName = false;
        waitingForSceneMidi = false;
        if (sceneNameTimeout != null) { mainHandler.removeCallbacks(sceneNameTimeout); sceneNameTimeout = null; }
        if (sceneMidiTimeout != null) { mainHandler.removeCallbacks(sceneMidiTimeout); sceneMidiTimeout = null; }
    }

    private void handleIncomingMidiMessage(byte[] message) {
        if (message == null || message.length == 0) return;

        synchronized (midiSysExLock) {
            for (byte rawValue : message) {
                int value = rawValue & 0xFF;
                if (value == 0xF0) { sysExBuffer.reset(); sysExBuffer.write(rawValue); continue; }
                if (sysExBuffer.size() == 0) continue;

                if (value == 0xF7) {
                    sysExBuffer.write(rawValue);
                    byte[] complete = sysExBuffer.toByteArray();
                    sysExBuffer.reset();

                    long now = System.currentTimeMillis();
                    if (lastProcessedSysEx != null && Arrays.equals(lastProcessedSysEx, complete) && now - lastProcessedSysExTime <= 300) continue;
                    lastProcessedSysEx = complete.clone();
                    lastProcessedSysExTime = now;
                    processCompleteSysEx(complete);
                    continue;
                }
                if (value >= 0xF8) continue;
                sysExBuffer.write(rawValue);
            }
        }
    }

    private void processCompleteSysEx(byte[] message) {
        if (waitingForSceneName && isCurrentSceneNameDt1(message)) {
            pendingSceneName = decodeCurrentSceneName(message);
            waitingForSceneName = false;
            if (sceneNameTimeout != null) { mainHandler.removeCallbacks(sceneNameTimeout); sceneNameTimeout = null; }
            mainHandler.postDelayed(this::requestCurrentSceneMidi, 40L);
            return;
        }

        if (waitingForSceneMidi && isCurrentSceneMidiDt1(message)) {
            int msb = message[11] & 0x7F;
            int lsb = message[12] & 0x7F;
            int pc = message[13] & 0x7F;
            waitingForSceneMidi = false;
            if (sceneMidiTimeout != null) { mainHandler.removeCallbacks(sceneMidiTimeout); sceneMidiTimeout = null; }
            final String finalName = pendingSceneName;
            final SceneReadListener listener = activeSceneReadListener;
            mainHandler.post(() -> { if (listener != null) listener.onSceneReadSuccess(finalName, msb, lsb, pc); });
        }
    }

    private boolean isRolandDt1(byte[] message) {
        return message != null && message.length >= 14 && (message[0] & 0xFF) == 0xF0 && (message[1] & 0xFF) == 0x41
                && (message[3] & 0xFF) == ROLAND_MODEL_ID_1 && (message[4] & 0xFF) == ROLAND_MODEL_ID_2 && (message[5] & 0xFF) == ROLAND_MODEL_ID_3
                && (message[6] & 0xFF) == ROLAND_COMMAND_DT1 && (message[message.length - 1] & 0xFF) == 0xF7;
    }

    private boolean isCurrentSceneNameDt1(byte[] msg) {
        return isRolandDt1(msg) && msg.length >= 29 && (msg[7] & 0xFF) == 0x01 && (msg[8] & 0xFF) == 0x00 && (msg[9] & 0xFF) == 0x00 && (msg[10] & 0xFF) == 0x00;
    }

    private boolean isCurrentSceneMidiDt1(byte[] msg) {
        return isRolandDt1(msg) && msg.length >= 16 && (msg[7] & 0xFF) == 0x00 && (msg[8] & 0xFF) == 0x10 && (msg[9] & 0xFF) == 0x00 && (msg[10] & 0xFF) == 0x00;
    }

    private String decodeCurrentSceneName(byte[] message) {
        StringBuilder name = new StringBuilder();
        for (int i = 0; i < SCENE_NAME_LENGTH; i++) {
            int value = message[11 + i] & 0x7F;
            name.append((value >= 0x20 && value <= 0x7E) ? (char) value : ' ');
        }
        String result = name.toString().trim();
        return result.isEmpty() ? "Unnamed Scene" : result;
    }

    private byte[] buildRolandRq1(int a1, int a2, int a3, int a4, int s1, int s2, int s3, int s4) {
        int checksum = calculateRolandChecksum(a1, a2, a3, a4, s1, s2, s3, s4);
        return new byte[] {
                (byte) 0xF0, (byte) 0x41, (byte) ROLAND_DEVICE_ID,
                (byte) ROLAND_MODEL_ID_1, (byte) ROLAND_MODEL_ID_2, (byte) ROLAND_MODEL_ID_3,
                (byte) ROLAND_COMMAND_RQ1, (byte) a1, (byte) a2, (byte) a3, (byte) a4,
                (byte) s1, (byte) s2, (byte) s3, (byte) s4, (byte) checksum, (byte) 0xF7
        };
    }

    private int calculateRolandChecksum(int... values) {
        int sum = 0;
        for (int value : values) sum += value & 0x7F;
        return (128 - (sum % 128)) & 0x7F;
    }

    public String getDeviceName(MidiDeviceInfo info) {
        if (info == null) return "Unknown";
        String name = info.getProperties().getString(MidiDeviceInfo.PROPERTY_NAME);
        return (name == null || name.trim().isEmpty()) ? ("MIDI #" + info.getId()) : name;
    }

    public String safeBleName(BluetoothDevice device) {
        try {
            String n = device.getName();
            return (n == null || n.trim().isEmpty()) ? device.getAddress() : n;
        } catch (SecurityException e) {
            return device.getAddress();
        }
    }
}
