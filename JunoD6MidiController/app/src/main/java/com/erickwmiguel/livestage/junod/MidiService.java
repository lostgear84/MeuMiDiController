package com.erickwmiguel.livestage.junod;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.midi.MidiDevice;
import android.media.midi.MidiDeviceInfo;
import android.media.midi.MidiInputPort;
import android.media.midi.MidiManager;
import android.media.midi.MidiOutputPort;
import android.media.midi.MidiReceiver;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;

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

    public interface BleScanListener {
        void onBleDeviceFound(BluetoothDevice device, String name);
    }

    private static final UUID BLE_MIDI_SERVICE_UUID =
            UUID.fromString("03B80E5A-EDE8-4B33-A751-6CE34EC4C700");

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

    private MidiDeviceInfo selectedSystemDeviceInfo;
    private MidiDevice systemMidiDevice;
    private MidiInputPort systemMidiInputPort;
    private MidiOutputPort systemMidiOutputPort;
    private MidiReceiver systemMidiReceiver;

    private MidiDevice bluetoothMidiDevice;
    private MidiInputPort bluetoothMidiInputPort;
    private MidiOutputPort bluetoothMidiOutputPort;
    private MidiReceiver bluetoothMidiReceiver;
    private String connectedBleName = "Bluetooth MIDI";

    private BluetoothLeScanner activeBleScanner;
    private ScanCallback activeScanCallback;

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

    private final MidiManager.DeviceCallback midiDeviceCallback = new MidiManager.DeviceCallback() {
        @Override
        public void onDeviceAdded(MidiDeviceInfo device) {
            mainHandler.post(() -> {
                refreshUsbDevices();
                openUsbDeviceIfNeeded();
            });
        }

        @Override
        public void onDeviceRemoved(MidiDeviceInfo device) {
            if (selectedSystemDeviceInfo != null && selectedSystemDeviceInfo.getId() == device.getId()) {
                mainHandler.post(() -> {
                    closeUsbDevice();
                    selectedSystemDeviceInfo = null;
                    refreshUsbDevices();
                });
            }
        }
    };

    public MidiService(Context context) {
        this.context = context.getApplicationContext();
        this.midiManager = (MidiManager) this.context.getSystemService(Context.MIDI_SERVICE);
    }

    public void setKeyboardProfile(Models.KeyboardProfile profile) {
        if (profile != null) this.keyboardProfile = profile;
    }

    public Models.KeyboardProfile getKeyboardProfile() { return keyboardProfile; }
    public void setStatusListener(StatusListener listener) { this.statusListener = listener; }

    public void start() {
        if (midiManager != null) midiManager.registerDeviceCallback(midiDeviceCallback, mainHandler);
        refreshUsbDevices();
        openUsbDeviceIfNeeded();
    }

    public void stop() {
        stopBleMidiScan();
        if (midiManager != null) midiManager.unregisterDeviceCallback(midiDeviceCallback);
        cancelSceneRead();
        closeBluetoothMidi();
        closeUsbDevice();
    }

    public boolean isBluetoothConnected() {
        return bluetoothMidiInputPort != null
                || (selectedSystemDeviceInfo != null
                && selectedSystemDeviceInfo.getType() != MidiDeviceInfo.TYPE_USB
                && systemMidiInputPort != null);
    }

    public MidiInputPort getActiveInputPort() {
        if (systemMidiInputPort != null) return systemMidiInputPort;
        return bluetoothMidiInputPort;
    }

    public String getCurrentStatusText(boolean english) {
        if (systemMidiInputPort != null && selectedSystemDeviceInfo != null) {
            String name = getDeviceName(selectedSystemDeviceInfo);
            boolean isUsb = selectedSystemDeviceInfo.getType() == MidiDeviceInfo.TYPE_USB;
            if (isUsb) {
                return english ? (name + "\nUSB-MIDI CONNECTED") : (name + "\nUSB-MIDI CONECTADO");
            } else {
                return english ? (name + "\nBLE MIDI (SYSTEM) CONNECTED") : (name + "\nBLE MIDI (SISTEMA) CONECTADO");
            }
        }
        if (bluetoothMidiInputPort != null) {
            return english ? (connectedBleName + "\nBLUETOOTH MIDI CONNECTED") : (connectedBleName + "\nMIDI BLUETOOTH CONECTADO");
        }
        if (selectedSystemDeviceInfo != null) {
            String name = getDeviceName(selectedSystemDeviceInfo);
            return english ? (name + "\nMIDI DETECTED") : (name + "\nMIDI DETECTADO");
        }
        return english ? "NO USB OR BLUETOOTH MIDI DETECTED" : "NENHUM DISPOSITIVO MIDI USB OU BLUETOOTH DETECTADO";
    }

    public boolean isAnyConnected() {
        return getActiveInputPort() != null || selectedSystemDeviceInfo != null;
    }

    private void notifyStatus() {
        if (statusListener != null) {
            statusListener.onMidiStatusChanged(getCurrentStatusText(false), getCurrentStatusText(true), isAnyConnected());
        }
    }

    private void notifyToast(String pt, String en, boolean longDur) {
        if (statusListener != null) statusListener.onToastMessage(pt, en, longDur);
    }

    public List<MidiDeviceInfo> getSystemMidiDevices() {
        List<MidiDeviceInfo> list = new ArrayList<>();
        if (midiManager == null) return list;
        MidiDeviceInfo[] devices = midiManager.getDevices();
        if (devices != null) {
            for (MidiDeviceInfo info : devices) {
                if (info.getOutputPortCount() > 0 || info.getInputPortCount() > 0) {
                    list.add(info);
                }
            }
        }
        return list;
    }

    public void refreshUsbDevices() {
        if (midiManager == null) return;
        MidiDeviceInfo[] devices = midiManager.getDevices();
        MidiDeviceInfo foundUsb = null;
        MidiDeviceInfo foundBleSystem = null;

        if (devices != null) {
            for (MidiDeviceInfo info : devices) {
                if (info.getOutputPortCount() == 0 && info.getInputPortCount() == 0) continue;
                if (info.getType() == MidiDeviceInfo.TYPE_USB && foundUsb == null) {
                    foundUsb = info;
                } else if (info.getType() != MidiDeviceInfo.TYPE_USB && foundBleSystem == null) {
                    foundBleSystem = info;
                }
            }
        }

        MidiDeviceInfo chosen = (foundUsb != null) ? foundUsb : foundBleSystem;
        if (chosen == null) {
            closeUsbDevice();
            selectedSystemDeviceInfo = null;
            notifyStatus();
            return;
        }

        if (selectedSystemDeviceInfo != null && selectedSystemDeviceInfo.getId() != chosen.getId()) {
            closeUsbDevice();
        }
        selectedSystemDeviceInfo = chosen;
        notifyStatus();
    }

    public void connectSystemMidiDevice(MidiDeviceInfo info) {
        if (info == null) return;
        closeBluetoothMidi();
        closeUsbDevice();
        selectedSystemDeviceInfo = info;
        openUsbDeviceIfNeeded();
    }

    public void openUsbDeviceIfNeeded() {
        if (systemMidiInputPort != null || systemMidiOutputPort != null || systemMidiDevice != null) return;
        if (midiManager == null || selectedSystemDeviceInfo == null) return;

        if (selectedSystemDeviceInfo.getType() != MidiDeviceInfo.TYPE_USB && bluetoothMidiDevice != null) {
            closeBluetoothMidi();
        }

        midiManager.openDevice(selectedSystemDeviceInfo, device -> {
            if (device == null) { mainHandler.post(this::notifyStatus); return; }
            systemMidiDevice = device;
            if (selectedSystemDeviceInfo.getOutputPortCount() > 0) {
                systemMidiInputPort = device.openInputPort(0);
            }
            if (selectedSystemDeviceInfo.getInputPortCount() > 0) {
                systemMidiOutputPort = device.openOutputPort(0);
                if (systemMidiOutputPort != null) {
                    systemMidiReceiver = new MidiReceiver() {
                        @Override
                        public void onSend(byte[] message, int offset, int count, long timestamp) {
                            byte[] received = new byte[count];
                            System.arraycopy(message, offset, received, 0, count);
                            handleIncomingMidiMessage(received);
                        }
                    };
                    systemMidiOutputPort.connect(systemMidiReceiver);
                }
            }
            mainHandler.post(this::notifyStatus);
        }, mainHandler);
    }

    public void closeUsbDevice() {
        if (systemMidiOutputPort != null) {
            if (systemMidiReceiver != null) { try { systemMidiOutputPort.disconnect(systemMidiReceiver); } catch (Exception ignored) {} }
            try { systemMidiOutputPort.close(); } catch (IOException ignored) {}
            systemMidiOutputPort = null;
            systemMidiReceiver = null;
        }
        if (systemMidiInputPort != null) { try { systemMidiInputPort.close(); } catch (IOException ignored) {} systemMidiInputPort = null; }
        if (systemMidiDevice != null) { try { systemMidiDevice.close(); } catch (IOException ignored) {} systemMidiDevice = null; }
    }

    public void startBleMidiScan(BleScanListener listener) {
        stopBleMidiScan();
        BluetoothManager bm = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        if (bm == null) return;
        BluetoothAdapter adapter = bm.getAdapter();
        if (adapter == null || !adapter.isEnabled()) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        activeBleScanner = adapter.getBluetoothLeScanner();
        if (activeBleScanner == null) return;

        List<ScanFilter> filters = new ArrayList<>();
        filters.add(new ScanFilter.Builder().setServiceUuid(new ParcelUuid(BLE_MIDI_SERVICE_UUID)).build());
        ScanSettings settings = new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build();

        activeScanCallback = new ScanCallback() {
            @Override
            public void onScanResult(int callbackType, ScanResult result) {
                BluetoothDevice dev = result.getDevice();
                if (dev != null && listener != null) {
                    mainHandler.post(() -> listener.onBleDeviceFound(dev, safeBleName(dev)));
                }
            }
        };
        try {
            activeBleScanner.startScan(filters, settings, activeScanCallback);
        } catch (Exception ignored) {}
    }

    public void stopBleMidiScan() {
        if (activeBleScanner != null && activeScanCallback != null) {
            try { activeBleScanner.stopScan(activeScanCallback); } catch (Exception ignored) {}
        }
        activeBleScanner = null;
        activeScanCallback = null;
    }

    public List<BluetoothDevice> getPairedBluetoothDevices() {
        List<BluetoothDevice> result = new ArrayList<>();
        BluetoothManager bm = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        if (bm == null) return result;
        BluetoothAdapter adapter = bm.getAdapter();
        if (adapter == null || !adapter.isEnabled()) return result;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            return result;
        }
        Set<BluetoothDevice> bonded = adapter.getBondedDevices();
        if (bonded != null) result.addAll(bonded);
        return result;
    }

    public void autoConnectBluetooth(String preferredAddress) {
        if (isBluetoothConnected() || midiManager == null) return;
        // Se o BLEMIDI / Sistema ja expos o dispositivo no MidiManager, usa ele sem abrir GATT duplicado
        for (MidiDeviceInfo info : getSystemMidiDevices()) {
            if (info.getType() != MidiDeviceInfo.TYPE_USB) {
                connectSystemMidiDevice(info);
                return;
            }
        }
        List<BluetoothDevice> paired = getPairedBluetoothDevices();
        if (paired.isEmpty()) return;
        BluetoothDevice target = null;
        if (preferredAddress != null) {
            for (BluetoothDevice d : paired) if (preferredAddress.equals(d.getAddress())) { target = d; break; }
        }
        if (target != null) connectBluetoothDevice(target, false);
    }

    public void connectBluetoothDevice(BluetoothDevice device, boolean showUserFeedback) {
        if (midiManager == null || device == null) return;
        stopBleMidiScan();

        // Verifica se o BLEMIDI ja registrou esse mesmo dispositivo no MidiManager para evitar conflito
        final String devName = safeBleName(device);
        for (MidiDeviceInfo info : getSystemMidiDevices()) {
            if (info.getType() != MidiDeviceInfo.TYPE_USB) {
                String sysName = getDeviceName(info);
                if (sysName.equalsIgnoreCase(devName) || sysName.toLowerCase().contains("midivalve") || devName.toLowerCase().contains("midivalve")) {
                    connectSystemMidiDevice(info);
                    if (showUserFeedback) {
                        notifyToast("Conectado via porta MIDI do sistema: " + sysName, "Connected via system MIDI port: " + sysName, false);
                    }
                    return;
                }
            }
        }

        midiManager.openBluetoothDevice(device, midiDev -> mainHandler.post(() -> {
            if (midiDev == null) {
                if (showUserFeedback) notifyToast("Não foi possível abrir " + devName + " como MIDI.", "Could not open " + devName + " as MIDI.", false);
                return;
            }
            closeBluetoothMidi();
            bluetoothMidiDevice = midiDev;
            connectedBleName = devName;
            MidiDeviceInfo info = midiDev.getInfo();
            if (info.getOutputPortCount() > 0) bluetoothMidiOutputPort = midiDev.openOutputPort(0);
            if (info.getInputPortCount() > 0) bluetoothMidiInputPort = midiDev.openInputPort(0);
            if (bluetoothMidiOutputPort != null) {
                bluetoothMidiReceiver = new MidiReceiver() {
                    @Override
                    public void onSend(byte[] message, int offset, int count, long timestamp) {
                        byte[] received = new byte[count];
                        System.arraycopy(message, offset, received, 0, count);
                        handleIncomingMidiMessage(received);
                    }
                };
                bluetoothMidiOutputPort.connect(bluetoothMidiReceiver);
            }
            notifyStatus();
            if (showUserFeedback) notifyToast("MIDI Bluetooth conectado: " + devName, "Bluetooth MIDI connected: " + devName, false);
        }), mainHandler);
    }

    public void closeBluetoothMidi() {
        if (bluetoothMidiOutputPort != null) {
            if (bluetoothMidiReceiver != null) { try { bluetoothMidiOutputPort.disconnect(bluetoothMidiReceiver); } catch (Exception ignored) {} }
            try { bluetoothMidiOutputPort.close(); } catch (Exception ignored) {}
            bluetoothMidiOutputPort = null;
            bluetoothMidiReceiver = null;
        }
        if (bluetoothMidiInputPort != null) { try { bluetoothMidiInputPort.close(); } catch (Exception ignored) {} bluetoothMidiInputPort = null; }
        if (bluetoothMidiDevice != null) { try { bluetoothMidiDevice.close(); } catch (Exception ignored) {} bluetoothMidiDevice = null; }
        notifyStatus();
    }

    public void sendUserScene(int sceneNumber) {
        if (sceneNumber < 1 || sceneNumber > 128) {
            notifyToast("Cena inválida no app: " + sceneNumber, "Invalid scene in app: " + sceneNumber, true);
            return;
        }
        MidiInputPort port = getActiveInputPort();
        if (port == null) {
            openUsbDeviceIfNeeded();
            notifyToast("MIDI desconectado. Conecte o cabo USB ou o Bluetooth.", "MIDI disconnected. Connect USB cable or Bluetooth.", true);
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
            String target = (systemMidiInputPort != null && selectedSystemDeviceInfo != null) ? getDeviceName(selectedSystemDeviceInfo) : connectedBleName;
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
            openUsbDeviceIfNeeded();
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
                try { port.send(message, 0, message.length); } catch (IOException e) {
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
            if (listener != null) listener.onSceneReadError("Leitura automática disponível apenas para o perfil JUNO-D / XPS-60.", "Auto-read is available only for JUNO-D / XPS-60.");
            return;
        }
        MidiInputPort port = getActiveInputPort();
        if (port == null) {
            openUsbDeviceIfNeeded();
            if (listener != null) listener.onSceneReadError("Conecte o cabo USB-MIDI ou o Bluetooth antes de ler a Scene.", "Connect USB-MIDI cable or Bluetooth before reading Scene.");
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
        try { port.send(request, 0, request.length); } catch (IOException e) {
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
        } catch (SecurityException e) { return device.getAddress(); }
    }
}
