package com.erickwmiguel.livestage.junod;

import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothDevice;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class MainActivity extends Activity {

    private static final int THEME_STANDARD_WHITE = 0;
    private static final int THEME_STANDARD_DARK = 1;

    private static final int REQUEST_BLUETOOTH_PERMISSIONS = 2001;
    private static final int REQUEST_EXPORT_BACKUP = 3001;
    private static final int REQUEST_IMPORT_BACKUP = 3002;

    private final List<Models.Bank> banks = new ArrayList<>();
    private final List<Models.Setlist> setlists = new ArrayList<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private StorageManager storage;
    private MidiService midiService;
    private Models.ThemePalette palette;
    private Models.KeyboardProfile selectedKeyboard;
    private boolean setupScreenVisible = false;

    private boolean splashVisible = false;
    private int selectedTheme = THEME_STANDARD_WHITE;
    private boolean englishMode = false;
    private boolean autoPreset1 = true;

    private int selectedBankIndex = -1;
    private int activePresetIndex = -1;
    private int selectedSetlistIndex = -1;
    private boolean performanceMode = false;
    private boolean performanceFromSetlist = false;
    private boolean setlistMode = false;

    private Spinner spinnerBanks;
    private LinearLayout layoutPresets;
    private TextView tvEmptyPresets;
    private Button btnNewPreset;
    private Button btnDeleteBank;
    private TextView tvMidiStatus;
    private TextView tvMidiStatusDot;
    private PopupWindow popup;

    private int pedalLeftKey;
    private int pedalRightKey;
    private int pedalMode;
    private int calibratingPedalStep = 0;
    private int tempCalibLeftKey;
    private TextView tvCalibrationPrompt;
    private AlertDialog calibrationDialog;
    private boolean leftHoldTriggered = false;
    private boolean rightHoldTriggered = false;

    private final Runnable leftHoldRunnable = () -> {
        leftHoldTriggered = true;
        triggerPedalPreviousSong();
    };

    private final Runnable rightHoldRunnable = () -> {
        rightHoldTriggered = true;
        triggerPedalNextSong();
    };

    private String tr(String pt, String en) {
        return englishMode ? en : pt;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        storage = new StorageManager(this);
        selectedTheme = storage.getSelectedTheme();
        englishMode = storage.isEnglishMode();
        autoPreset1 = storage.isAutoPreset1();
        pedalLeftKey = storage.getPedalLeftKey();
        pedalRightKey = storage.getPedalRightKey();
        pedalMode = storage.getPedalMode();
        selectedKeyboard = Models.findKeyboardById(storage.getSelectedKeyboardId());

        applySelectedTheme();
        configureSystemBars();

        storage.loadBanks(banks);
        storage.loadSetlists(setlists, banks);

        midiService = new MidiService(this);
        midiService.setKeyboardProfile(selectedKeyboard);
        midiService.setStatusListener(new MidiService.StatusListener() {
            @Override
            public void onMidiStatusChanged(String textPt, String textEn, boolean connected) {
                updateMidiStatus(tr(textPt, textEn), connected);
            }

            @Override
            public void onToastMessage(String msgPt, String msgEn, boolean longDuration) {
                Toast.makeText(
                        MainActivity.this,
                        tr(msgPt, msgEn),
                        longDuration ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT
                ).show();
            }
        });

        showSplashScreen();
    }

    @Override
    protected void onResume() {
        super.onResume();
        midiService.start();
        if (!midiService.isBluetoothConnected()) {
            requestBluetoothPermissionsAndConnect();
        }
        applyPerformanceWindowFlags(performanceMode);
    }

    @Override
    protected void onPause() {
        midiService.stop();
        applyPerformanceWindowFlags(false);
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (performanceMode) {
            showEditorMode();
        } else if (setlistMode) {
            setlistMode = false;
            showEditorMode();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int keyCode = event.getKeyCode();

        if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_HOME
                || keyCode == KeyEvent.KEYCODE_APP_SWITCH || keyCode == KeyEvent.KEYCODE_POWER) {
            return super.dispatchKeyEvent(event);
        }

        if (calibratingPedalStep > 0) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                handlePedalCalibrationKey(keyCode);
            }
            return true;
        }

        if (performanceMode) {
            if (isLeftPedalKey(keyCode)) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    if (pedalMode == 1) {
                        triggerPedalNextPreset();
                    } else {
                        leftHoldTriggered = false;
                        mainHandler.removeCallbacks(leftHoldRunnable);
                        mainHandler.postDelayed(leftHoldRunnable, 550L);
                    }
                } else if (event.getAction() == KeyEvent.ACTION_UP) {
                    if (pedalMode == 0) {
                        mainHandler.removeCallbacks(leftHoldRunnable);
                        if (!leftHoldTriggered) {
                            triggerPedalPreviousPreset();
                        }
                    }
                }
                return true;
            }
            if (isRightPedalKey(keyCode)) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    if (pedalMode == 1) {
                        triggerPedalNextSong();
                    } else {
                        rightHoldTriggered = false;
                        mainHandler.removeCallbacks(rightHoldRunnable);
                        mainHandler.postDelayed(rightHoldRunnable, 550L);
                    }
                } else if (event.getAction() == KeyEvent.ACTION_UP) {
                    if (pedalMode == 0) {
                        mainHandler.removeCallbacks(rightHoldRunnable);
                        if (!rightHoldTriggered) {
                            triggerPedalNextPreset();
                        }
                    }
                }
                return true;
            }
        }

        return super.dispatchKeyEvent(event);
    }

    private boolean isLeftPedalKey(int keyCode) {
        if (keyCode == pedalLeftKey) return true;
        if (pedalLeftKey == KeyEvent.KEYCODE_PAGE_UP) {
            return keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                    || keyCode == KeyEvent.KEYCODE_DPAD_UP
                    || keyCode == KeyEvent.KEYCODE_SPACE
                    || keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS;
        }
        return false;
    }

    private boolean isRightPedalKey(int keyCode) {
        if (keyCode == pedalRightKey) return true;
        if (pedalRightKey == KeyEvent.KEYCODE_PAGE_DOWN) {
            return keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                    || keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                    || keyCode == KeyEvent.KEYCODE_ENTER
                    || keyCode == KeyEvent.KEYCODE_MEDIA_NEXT;
        }
        return false;
    }

    private void triggerPedalPreviousPreset() {
        if (!hasSelectedBank()) return;
        Models.Bank bank = banks.get(selectedBankIndex);
        int limit = Math.min(bank.presets.size(), 8);
        if (limit == 0) return;

        if (activePresetIndex <= 0) {
            activePresetIndex = limit - 1;
        } else {
            activePresetIndex--;
        }
        applyPresetAndRefreshPerformance(bank, bank.presets.get(activePresetIndex));
    }

    private void triggerPedalNextPreset() {
        if (!hasSelectedBank()) return;
        Models.Bank bank = banks.get(selectedBankIndex);
        int limit = Math.min(bank.presets.size(), 8);
        if (limit == 0) return;

        if (activePresetIndex < 0 || activePresetIndex >= limit - 1) {
            activePresetIndex = 0;
        } else {
            activePresetIndex++;
        }
        applyPresetAndRefreshPerformance(bank, bank.presets.get(activePresetIndex));
    }

    private void triggerPedalPreviousSong() {
        if (performanceFromSetlist && selectedSetlistIndex >= 0 && selectedSetlistIndex < setlists.size()) {
            Models.Setlist setlist = setlists.get(selectedSetlistIndex);
            if (setlist.currentMusicIndex > 0) {
                switchSetlistSong(setlist, setlist.currentMusicIndex - 1);
            } else {
                Toast.makeText(this, tr("Início da playlist.", "Start of playlist."), Toast.LENGTH_SHORT).show();
            }
        } else if (banks.size() > 1 && hasSelectedBank()) {
            int prevIdx = (selectedBankIndex - 1 + banks.size()) % banks.size();
            selectedBankIndex = prevIdx;
            selectSongScene(banks.get(prevIdx));
            buildPerformanceScreen();
        }
    }

    private void triggerPedalNextSong() {
        if (performanceFromSetlist && selectedSetlistIndex >= 0 && selectedSetlistIndex < setlists.size()) {
            Models.Setlist setlist = setlists.get(selectedSetlistIndex);
            if (setlist.currentMusicIndex < setlist.bankIds.size() - 1) {
                switchSetlistSong(setlist, setlist.currentMusicIndex + 1);
            } else {
                Toast.makeText(
                        this,
                        tr("Fim da playlist.", "End of playlist."),
                        Toast.LENGTH_SHORT
                ).show();
            }
        } else if (banks.size() > 1 && hasSelectedBank()) {
            int nextBankIdx = (selectedBankIndex + 1) % banks.size();
            selectedBankIndex = nextBankIdx;
            selectSongScene(banks.get(nextBankIdx));
            buildPerformanceScreen();
        }
    }

    private void showPedalCalibrationDialog() {
        calibratingPedalStep = 1;

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(20), dp(12), dp(20), dp(12));

        TextView desc = createSecondaryText(
                tr(
                        "Cube Turner detectado automaticamente nos modos PageUp/Down, Setas e Space/Enter.\n\n"
                                + "Modo atual:\n"
                                + (pedalMode == 0
                                        ? "• Esq (toque): Preset Ant. | (segurar): Música Ant.\n• Dir (toque): Próx. Preset | (segurar): Próx. Música"
                                        : "• Esq (toque): Próximo Preset (loop)\n• Dir (toque): Próxima Música")
                                + "\n\nTeclas salvas: Esq=" + KeyEvent.keyCodeToString(pedalLeftKey)
                                + " | Dir=" + KeyEvent.keyCodeToString(pedalRightKey),
                        "Cube Turner auto-detected in PageUp/Down, Arrows and Space/Enter modes.\n\n"
                                + "Current mode:\n"
                                + (pedalMode == 0
                                        ? "• Left (tap): Prev Preset | (hold): Prev Song\n• Right (tap): Next Preset | (hold): Next Song"
                                        : "• Left (tap): Next Preset (loop)\n• Right (tap): Next Song")
                                + "\n\nSaved keys: Left=" + KeyEvent.keyCodeToString(pedalLeftKey)
                                + " | Right=" + KeyEvent.keyCodeToString(pedalRightKey)
                ),
                12,
                false
        );
        layout.addView(desc, marginParams(-1, -2, 0, 0, 0, dp(10)));

        Button btnSwitchMode = createOutlineButton(
                pedalMode == 0
                        ? tr("ALTERNAR PARA MODO B (ESQ=PRESET / DIR=MÚSICA)", "SWITCH TO MODE B (LEFT=PRESET / RIGHT=SONG)")
                        : tr("ALTERNAR PARA MODO A (ESQ/DIR PRESETS + SEGURAR MÚSICA)", "SWITCH TO MODE A (LEFT/RIGHT PRESETS + HOLD SONG)")
        );
        btnSwitchMode.setTextSize(10);
        btnSwitchMode.setOnClickListener(v -> {
            pedalMode = (pedalMode == 0) ? 1 : 0;
            storage.setPedalMode(pedalMode);
            calibratingPedalStep = 0;
            if (calibrationDialog != null && calibrationDialog.isShowing()) {
                calibrationDialog.dismiss();
            }
            showPedalCalibrationDialog();
        });
        layout.addView(btnSwitchMode, marginParams(-1, dp(42), 0, 0, 0, dp(12)));

        tvCalibrationPrompt = createAccentText(
                tr("1/2 → APERTE O PEDAL ESQUERDO DO CUBE TURNER...", "1/2 → PRESS LEFT PEDAL ON CUBE TURNER..."),
                13,
                true
        );
        tvCalibrationPrompt.setGravity(Gravity.CENTER);
        tvCalibrationPrompt.setPadding(dp(12), dp(14), dp(12), dp(14));
        tvCalibrationPrompt.setBackground(createPanelBackground(palette.panelStrong, palette.accent, 12));
        layout.addView(tvCalibrationPrompt);

        calibrationDialog = new AlertDialog.Builder(this)
                .setTitle(tr("CUBE TURNER (2 PEDAIS)", "CUBE TURNER (2 PEDALS)"))
                .setView(layout)
                .setNeutralButton(tr("PADRÃO", "DEFAULT"), (d, w) -> {
                    calibratingPedalStep = 0;
                    pedalLeftKey = KeyEvent.KEYCODE_PAGE_UP;
                    pedalRightKey = KeyEvent.KEYCODE_PAGE_DOWN;
                    storage.setPedalKeys(pedalLeftKey, pedalRightKey);
                    Toast.makeText(
                            this,
                            tr("Padrão Cube Turner restaurado.", "Cube Turner defaults restored."),
                            Toast.LENGTH_SHORT
                    ).show();
                })
                .setNegativeButton(tr("FECHAR", "CLOSE"), (d, w) -> calibratingPedalStep = 0)
                .setOnDismissListener(d -> calibratingPedalStep = 0)
                .create();

        calibrationDialog.show();
    }

    private void handlePedalCalibrationKey(int keyCode) {
        if (calibratingPedalStep == 1) {
            tempCalibLeftKey = keyCode;
            calibratingPedalStep = 2;
            if (tvCalibrationPrompt != null) {
                tvCalibrationPrompt.setText(
                        tr(
                                "Esquerdo OK (" + KeyEvent.keyCodeToString(keyCode) + ")\n2/2 → APERTE O PEDAL DIREITO...",
                                "Left OK (" + KeyEvent.keyCodeToString(keyCode) + ")\n2/2 → PRESS RIGHT PEDAL..."
                        )
                );
            }
        } else if (calibratingPedalStep == 2) {
            pedalLeftKey = tempCalibLeftKey;
            pedalRightKey = keyCode;
            calibratingPedalStep = 0;
            storage.setPedalKeys(pedalLeftKey, pedalRightKey);
            if (calibrationDialog != null && calibrationDialog.isShowing()) {
                calibrationDialog.dismiss();
            }
            Toast.makeText(
                    this,
                    tr("Cube Turner calibrado e salvo!", "Cube Turner calibrated and saved!"),
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    private void applyPerformanceWindowFlags(boolean active) {
        Window window = getWindow();
        if (window == null) return;

        if (active) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
            );
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            window.getDecorView().setSystemUiVisibility(0);
        }
    }

    private void startExportBackup() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, "LiveStage_JunoD_Backup.json");
        startActivityForResult(intent, REQUEST_EXPORT_BACKUP);
    }

    private void startImportBackup() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, REQUEST_IMPORT_BACKUP);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();

        if (requestCode == REQUEST_EXPORT_BACKUP) {
            String json = storage.exportBackupJson(banks, setlists);
            if (json == null) return;
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out != null) {
                    out.write(json.getBytes(StandardCharsets.UTF_8));
                    Toast.makeText(
                            this,
                            tr("Backup exportado com sucesso!", "Backup exported successfully!"),
                            Toast.LENGTH_LONG
                    ).show();
                }
            } catch (Exception e) {
                Toast.makeText(this, tr("Erro ao salvar backup.", "Error saving backup."), Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQUEST_IMPORT_BACKUP) {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) return;
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append('\n');
                }
                if (storage.importBackupJson(sb.toString(), banks, setlists)) {
                    selectedBankIndex = banks.isEmpty() ? -1 : 0;
                    activePresetIndex = -1;
                    selectedSetlistIndex = -1;
                    buildMainScreen();
                    Toast.makeText(
                            this,
                            tr("Backup restaurado com sucesso!", "Backup restored successfully!"),
                            Toast.LENGTH_LONG
                    ).show();
                } else {
                    Toast.makeText(this, tr("Arquivo de backup inválido.", "Invalid backup file."), Toast.LENGTH_LONG).show();
                }
            } catch (Exception e) {
                Toast.makeText(this, tr("Erro ao ler arquivo de backup.", "Error reading backup file."), Toast.LENGTH_LONG).show();
            }
        }
    }

    private void applySelectedTheme() {
        if (selectedTheme == THEME_STANDARD_DARK) {
            palette = new Models.ThemePalette(
                    R.drawable.standard_dark,
                    Color.rgb(8, 8, 8),
                    Color.argb(20, 0, 0, 0),
                    Color.argb(225, 22, 22, 22),
                    Color.rgb(16, 16, 16),
                    Color.rgb(28, 28, 28),
                    Color.rgb(255, 92, 0),
                    Color.rgb(255, 135, 55),
                    Color.rgb(205, 55, 0),
                    Color.rgb(245, 245, 245),
                    Color.rgb(175, 175, 175),
                    Color.rgb(20, 20, 20),
                    Color.rgb(75, 75, 75),
                    Color.rgb(35, 35, 35),
                    Color.rgb(255, 112, 20),
                    Color.rgb(145, 55, 10),
                    Color.rgb(255, 180, 110)
            );
            return;
        }

        palette = new Models.ThemePalette(
                R.drawable.standard_white,
                Color.rgb(248, 248, 248),
                Color.argb(8, 255, 255, 255),
                Color.argb(235, 255, 255, 255),
                Color.rgb(242, 242, 242),
                Color.rgb(232, 232, 232),
                Color.rgb(255, 92, 0),
                Color.rgb(255, 135, 55),
                Color.rgb(205, 55, 0),
                Color.rgb(25, 25, 25),
                Color.rgb(95, 95, 95),
                Color.WHITE,
                Color.rgb(195, 195, 195),
                Color.rgb(225, 225, 225),
                Color.rgb(55, 55, 55),
                Color.rgb(130, 130, 130),
                Color.rgb(40, 40, 40)
        );
    }

    private void configureSystemBars() {
        Window window = getWindow();
        window.setStatusBarColor(palette.background);
        window.setNavigationBarColor(palette.background);
    }

    private void selectTheme(int theme) {
        selectedTheme = theme;
        storage.setSelectedTheme(selectedTheme);
        applySelectedTheme();
        configureSystemBars();
        redrawCurrentScreen();
    }

    private void toggleEnglishMode() {
        englishMode = !englishMode;
        storage.setEnglishMode(englishMode);
        redrawCurrentScreen();
    }

    private void toggleAutoPreset1() {
        autoPreset1 = !autoPreset1;
        storage.setAutoPreset1(autoPreset1);
        redrawCurrentScreen();
    }

    private void redrawCurrentScreen() {
        if (setupScreenVisible) {
            buildKeyboardSetupScreen();
        } else if (performanceMode) {
            buildPerformanceScreen();
        } else if (setlistMode) {
            buildSetlistScreen();
        } else {
            buildMainScreen();
        }
    }

    private void showEditorMode() {
        performanceMode = false;
        performanceFromSetlist = false;
        activePresetIndex = -1;
        applyPerformanceWindowFlags(false);
        buildMainScreen();
    }

    private void showPerformanceMode() {
        if (setlistMode && selectedSetlistIndex >= 0 && selectedSetlistIndex < setlists.size()) {
            performanceFromSetlist = true;
            performanceMode = true;
            applyPerformanceWindowFlags(true);
            buildPerformanceScreen();
            return;
        }
        if (!hasSelectedBank()) {
            Toast.makeText(
                    this,
                    tr(
                            "Crie ou selecione uma cena antes de entrar no modo Performance.",
                            "Create or select a scene before entering Performance mode."
                    ),
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        performanceMode = true;
        activePresetIndex = -1;
        applyPerformanceWindowFlags(true);
        buildPerformanceScreen();
    }

    private boolean hasSelectedBank() {
        return selectedBankIndex >= 0 && selectedBankIndex < banks.size();
    }

    private FrameLayout createScreenWithBackground() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(palette.background);

        ImageView background = new ImageView(this);
        background.setImageResource(palette.backgroundImageResId);
        background.setScaleType(ImageView.ScaleType.CENTER_CROP);

        View overlay = new View(this);
        overlay.setBackgroundColor(palette.screenOverlay);

        root.addView(background, new FrameLayout.LayoutParams(-1, -1));
        root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));

        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(
                    insets.getSystemWindowInsetLeft(),
                    insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(),
                    insets.getSystemWindowInsetBottom()
            );
            return insets;
        });
        root.requestApplyInsets();
        return root;
    }

    private void showSplashScreen() {
        splashVisible = true;
        FrameLayout root = new FrameLayout(this);
        boolean useDarkSplash = selectedTheme == THEME_STANDARD_DARK;
        root.setBackgroundColor(useDarkSplash ? Color.BLACK : Color.WHITE);

        ImageView splashImage = new ImageView(this);
        splashImage.setImageResource(useDarkSplash ? R.drawable.splash_dark : R.drawable.splash_white);
        splashImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        splashImage.setClickable(true);

        root.addView(splashImage, new FrameLayout.LayoutParams(-1, -1));

        View.OnClickListener startListener = v -> {
            if (!splashVisible) return;
            splashVisible = false;
            buildKeyboardSetupScreen();
        };

        root.setOnClickListener(startListener);
        splashImage.setOnClickListener(startListener);
        setContentView(root);
    }

    private void buildMainScreen() {
        performanceMode = false;
        applyPerformanceWindowFlags(false);

        FrameLayout root = createScreenWithBackground();
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(14), dp(16), dp(24));
        scroll.addView(content);

        Button btnTopKb = createOutlineButton(tr("⇄ TROCAR TECLADO (" + selectedKeyboard.shortBadge + ")", "⇄ CHANGE KEYBOARD (" + selectedKeyboard.shortBadge + ")"));
        btnTopKb.setTextSize(11);
        btnTopKb.setOnClickListener(v -> buildKeyboardSetupScreen());
        content.addView(btnTopKb, marginParams(-1, dp(38), 0, 0, 0, dp(8)));

        addEditorHeader(content);
        addMidiSection(content);
        addPerformanceBox(content);
        addBackupBox(content);
        addBankSection(content);
        addPresetSection(content);

        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        configureBankSpinner();
    }

    private void addThemeSelector(LinearLayout parent) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 0, 0, dp(12));

        Button white = createToggleButton(tr("TEMA CLARO", "LIGHT THEME"), selectedTheme == THEME_STANDARD_WHITE);
        Button dark = createToggleButton(tr("TEMA ESCURO", "DARK THEME"), selectedTheme == THEME_STANDARD_DARK);
        Button english = createToggleButton("ENGLISH", englishMode);

        white.setOnClickListener(v -> selectTheme(THEME_STANDARD_WHITE));
        dark.setOnClickListener(v -> selectTheme(THEME_STANDARD_DARK));
        english.setOnClickListener(v -> toggleEnglishMode());

        row.addView(white, new LinearLayout.LayoutParams(0, dp(34), 1));
        row.addView(dark, marginParams(0, dp(34), dp(6), 0, 0, 0, 1));
        row.addView(english, marginParams(0, dp(34), dp(6), 0, 0, 0, 1));

        parent.addView(row);
    }

    private void addEditorHeader(LinearLayout parent) {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(20), dp(8), dp(20), dp(8));
        header.setBackground(createPanelBackground(palette.panelBackground, palette.border, 18));

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView rolandText = createPrimaryText("LiveStage", 36, true);
        rolandText.setTextColor(palette.accent);
        topRow.addView(rolandText);

        TextView separator = createPrimaryText("  |  ", 28, false);
        separator.setTextColor(palette.border);
        topRow.addView(separator);

        LinearLayout junoBlock = new LinearLayout(this);
        junoBlock.setOrientation(LinearLayout.VERTICAL);

        TextView junoText = createPrimaryText(selectedKeyboard.shortBadge, 13, true);
        junoBlock.addView(junoText);

        TextView midiText = createSecondaryText("MIDI CONTROLLER", 7, true);
        midiText.setLetterSpacing(0.15f);
        midiText.setPadding(0, dp(2), 0, 0);
        junoBlock.addView(midiText);

        topRow.addView(junoBlock);
        header.addView(topRow, marginParams(-1, -2, 0, 0, 0, dp(8)));

        TextView description = createSecondaryText(
                tr(
                        "GERENCIE SUAS CENAS, CRIE PRESETS MULTIPARTS E ORGANIZE PLAYLISTS NO JUNO-D",
                        "MANAGE YOUR SCENES, CREATE MULTIPART PRESETS AND ORGANIZE PLAYLISTS ON JUNO-D"
                ),
                11,
                true
        );
        header.addView(description);
        parent.addView(header, marginParams(-1, -2, 0, 0, 0, dp(8)));
    }

    private void addMidiSection(LinearLayout parent) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(8), dp(18), dp(8));
        card.setBackground(createPanelBackground(palette.panelBackground, palette.border, 14));

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        tvMidiStatusDot = createSecondaryText("● ", 16, true);
        tvMidiStatusDot.setTextColor(midiService.isAnyConnected() ? palette.accent : palette.textSecondary);
        topRow.addView(tvMidiStatusDot);

        TextView usbMidiText = createPrimaryText("USB / BLE MIDI", 18, true);
        usbMidiText.setTextColor(palette.accent);
        topRow.addView(usbMidiText);
        card.addView(topRow);

        tvMidiStatus = createSecondaryText(midiService.getCurrentStatusText(englishMode), 11, true);
        tvMidiStatus.setPadding(0, dp(6), 0, dp(10));
        card.addView(tvMidiStatus);

        LinearLayout connRow = new LinearLayout(this);
        connRow.setOrientation(LinearLayout.HORIZONTAL);

        Button refresh = createPrimaryActionButton(tr("ATUALIZAR USB", "REFRESH USB"));
        refresh.setOnClickListener(v -> {
            midiService.refreshUsbDevices();
            midiService.openUsbDeviceIfNeeded();
        });

        Button bleSelect = createOutlineButton("BLUETOOTH MIDI");
        bleSelect.setOnClickListener(v -> showBluetoothDeviceSelector());

        connRow.addView(refresh, new LinearLayout.LayoutParams(0, dp(34), 1));
        connRow.addView(bleSelect, marginParams(0, dp(34), dp(8), 0, 0, 0, 1));
        card.addView(connRow);

        Button readCurrentScene = createPrimaryActionButton(
                tr("LER CENA ATUAL DO JUNO-D", "READ CURRENT SCENE FROM JUNO-D")
        );
        readCurrentScene.setOnClickListener(v -> showReadCurrentSceneConfirmation());
        card.addView(readCurrentScene, marginParams(-1, dp(34), 0, dp(8), 0, 0));

        parent.addView(card, marginParams(-1, -2, 0, 0, 0, dp(8)));
    }

    private void addPerformanceBox(LinearLayout parent) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(10), dp(18), dp(10));
        card.setClickable(true);
        card.setFocusable(true);
        card.setBackground(createPanelBackground(palette.panelBackground, palette.border, 14));
        card.setOnClickListener(v -> showPerformanceMode());

        TextView title = createPrimaryText(tr("MODO PERFORMANCE", "PERFORMANCE MODE"), 18, true);
        title.setClickable(false);
        card.addView(title, marginParams(-1, -2, 0, 0, 0, dp(4)));

        TextView subtitle = createSecondaryText(
                tr("TOQUE AQUI PARA ENTRAR NO MODO PERFORMANCE (TELA SEMPRE ATIVA)", "TAP HERE TO ENTER PERFORMANCE MODE (KEEP SCREEN ON)"),
                10f,
                true
        );
        subtitle.setClickable(false);
        card.addView(subtitle, marginParams(-1, -2, 0, 0, 0, dp(10)));

        LinearLayout playlistRow = new LinearLayout(this);
        playlistRow.setOrientation(LinearLayout.HORIZONTAL);

        Button playlistButton = createPrimaryActionButton("⚙ PLAYLISTS");
        playlistButton.setTextSize(11);
        playlistButton.setOnClickListener(v -> {
            setlistMode = true;
            selectedSetlistIndex = -1;
            buildSetlistScreen();
        });

        Button managePlaylistButton = createPrimaryActionButton(tr("+ CRIAR PLAYLIST", "+ CREATE PLAYLIST"));
        managePlaylistButton.setTextSize(11);
        managePlaylistButton.setOnClickListener(v -> showCreatePlaylistDialog());

        playlistRow.addView(playlistButton, new LinearLayout.LayoutParams(0, dp(38), 1));
        playlistRow.addView(managePlaylistButton, marginParams(0, dp(38), dp(8), 0, 0, 0, 1));
        card.addView(playlistRow, marginParams(-1, -2, 0, 0, 0, dp(6)));

        LinearLayout stageToolsRow = new LinearLayout(this);
        stageToolsRow.setOrientation(LinearLayout.HORIZONTAL);

        Button btnPedal = createOutlineButton("🦶 CUBE TURNER");
        btnPedal.setTextSize(10);
        btnPedal.setOnClickListener(v -> showPedalCalibrationDialog());

        Button btnAutoP1 = createToggleButton(
                autoPreset1 ? "AUTO PRESET 1: ON" : "AUTO PRESET 1: OFF",
                autoPreset1
        );
        btnAutoP1.setOnClickListener(v -> toggleAutoPreset1());

        stageToolsRow.addView(btnPedal, new LinearLayout.LayoutParams(0, dp(36), 1));
        stageToolsRow.addView(btnAutoP1, marginParams(0, dp(36), dp(8), 0, 0, 0, 1));
        card.addView(stageToolsRow);

        parent.addView(card, marginParams(-1, -2, 0, 0, 0, dp(8)));
    }

    private void addBackupBox(LinearLayout parent) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        Button btnExport = createOutlineButton(tr("💾 EXPORTAR BACKUP", "💾 EXPORT BACKUP"));
        btnExport.setTextSize(10);
        btnExport.setOnClickListener(v -> startExportBackup());

        Button btnImport = createOutlineButton(tr("📂 IMPORTAR BACKUP", "📂 IMPORT BACKUP"));
        btnImport.setTextSize(10);
        btnImport.setOnClickListener(v -> startImportBackup());

        row.addView(btnExport, new LinearLayout.LayoutParams(0, dp(34), 1));
        row.addView(btnImport, marginParams(0, dp(34), dp(8), 0, 0, 0, 1));
        parent.addView(row, marginParams(-1, -2, 0, 0, 0, dp(8)));
    }

    private void addBankSection(LinearLayout parent) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(10), dp(18), dp(8));
        card.setBackground(createPanelBackground(palette.panelBackground, palette.border, 14));

        TextView musicasText = createPrimaryText(tr("CENAS", "SCENES"), 18, true);
        musicasText.setTextColor(palette.accent);
        card.addView(musicasText);

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(8)));
        card.addView(spacer);

        spinnerBanks = new Spinner(this);
        spinnerBanks.setPadding(dp(8), 0, dp(8), 0);
        spinnerBanks.setBackground(createRoundedBackground(
                palette.panelStrong, palette.secondaryAccentDark, 12, 1
        ));
        card.addView(spinnerBanks, new LinearLayout.LayoutParams(-1, dp(50)));

        LinearLayout buttons = new LinearLayout(this);

        Button add = createPrimaryActionButton(tr("ADICIONAR", "ADD"));
        add.setOnClickListener(v -> showCreateBankDialog());

        Button edit = createPrimaryActionButton(tr("EDITAR", "EDIT"));
        edit.setOnClickListener(v -> showEditBankDialog());

        btnDeleteBank = createOutlineButton(tr("EXCLUIR", "DELETE"));
        btnDeleteBank.setOnClickListener(v -> showDeleteBankDialog());

        buttons.addView(add, new LinearLayout.LayoutParams(0, dp(34), 1));
        buttons.addView(edit, marginParams(0, dp(34), dp(8), 0, 0, 0, 1));
        buttons.addView(btnDeleteBank, marginParams(0, dp(34), dp(8), 0, 0, 0, 1));

        card.addView(buttons, marginParams(-1, -2, 0, dp(10), 0, 0));
        parent.addView(card, marginParams(-1, -2, 0, 0, 0, dp(8)));
    }

    private void addPresetSection(LinearLayout parent) {
        btnNewPreset = createPrimaryActionButton(tr("+ NOVO PRESET", "+ NEW PRESET"));
        btnNewPreset.setOnClickListener(v -> {
            if (hasSelectedBank()) {
                showPresetEditor(null, -1);
            }
        });
        parent.addView(btnNewPreset, marginParams(-1, dp(37), 0, 0, 0, dp(10)));

        tvEmptyPresets = createSecondaryText(tr("NENHUM PRESET NESTA CENA", "NO PRESETS IN THIS SCENE"), 11, true);
        tvEmptyPresets.setGravity(Gravity.CENTER);
        tvEmptyPresets.setPadding(dp(16), dp(24), dp(16), dp(24));
        tvEmptyPresets.setBackground(createPanelBackground(palette.panelBackground, palette.border, 14));
        parent.addView(tvEmptyPresets, marginParams(-1, -2, 0, 0, 0, dp(8)));

        layoutPresets = new LinearLayout(this);
        layoutPresets.setOrientation(LinearLayout.VERTICAL);
        parent.addView(layoutPresets);
    }

    private void addPresetCard(Models.Bank bank, Models.Preset preset, int index) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setBackground(createPanelBackground(palette.panelBackground, palette.border, 18));
        card.setClickable(true);
        card.setOnClickListener(v -> showPresetEditor(preset, index));

        TextView name = createPrimaryText((index + 1) + ". " + preset.name, 18, true);
        card.addView(name);
        card.addView(
                createSecondaryText(preset.getActivePartsSummary(), 12, false),
                marginParams(-1, -2, 0, dp(6), 0, dp(10))
        );

        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);

        Button apply = createPrimaryActionButton(tr("APLICAR", "APPLY"));
        apply.setOnClickListener(v -> applyPresetOnly(preset));

        Button upBtn = createOutlineButton("▲");
        upBtn.setPadding(0, 0, 0, 0);
        upBtn.setOnClickListener(v -> {
            if (index > 0) {
                Collections.swap(bank.presets, index, index - 1);
                storage.saveBanks(banks);
                refreshPresetList();
            }
        });

        Button downBtn = createOutlineButton("▼");
        downBtn.setPadding(0, 0, 0, 0);
        downBtn.setOnClickListener(v -> {
            if (index < bank.presets.size() - 1) {
                Collections.swap(bank.presets, index, index + 1);
                storage.saveBanks(banks);
                refreshPresetList();
            }
        });

        Button dupBtn = createOutlineButton("⧉");
        dupBtn.setPadding(0, 0, 0, 0);
        dupBtn.setOnClickListener(v -> {
            bank.presets.add(index + 1, preset.copy(preset.name + " (2)"));
            storage.saveBanks(banks);
            refreshPresetList();
            Toast.makeText(
                    this,
                    tr("Preset duplicado.", "Preset duplicated."),
                    Toast.LENGTH_SHORT
            ).show();
        });

        Button delete = createOutlineButton("✕");
        delete.setPadding(0, 0, 0, 0);
        delete.setOnClickListener(v -> showDeletePresetDialog(preset, index));

        actionRow.addView(apply, new LinearLayout.LayoutParams(0, dp(34), 2.2f));
        actionRow.addView(upBtn, marginParams(dp(38), dp(34), dp(6), 0, 0, 0));
        actionRow.addView(downBtn, marginParams(dp(38), dp(34), dp(4), 0, 0, 0));
        actionRow.addView(dupBtn, marginParams(dp(38), dp(34), dp(4), 0, 0, 0));
        actionRow.addView(delete, marginParams(dp(38), dp(34), dp(4), 0, 0, 0));

        card.addView(actionRow);
        layoutPresets.addView(card, marginParams(-1, -2, 0, 0, 0, dp(10)));
    }

    private void buildPerformanceScreen() {
        applyPerformanceWindowFlags(true);
        FrameLayout root = createScreenWithBackground();

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(14), dp(16), dp(18));

        LinearLayout topHeader = new LinearLayout(this);
        topHeader.setOrientation(LinearLayout.HORIZONTAL);
        topHeader.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = createPrimaryText(tr("MODO PERFORMANCE", "PERFORMANCE MODE"), 12, true);
        title.setLetterSpacing(0.10f);
        topHeader.addView(title, new LinearLayout.LayoutParams(0, -2, 1));

        Button pedalMiniBtn = createOutlineButton("🦶 PEDAL");
        pedalMiniBtn.setTextSize(10);
        pedalMiniBtn.setOnClickListener(v -> showPedalCalibrationDialog());
        topHeader.addView(pedalMiniBtn, new LinearLayout.LayoutParams(-2, dp(32)));

        content.addView(topHeader, marginParams(-1, -2, dp(2), 0, dp(2), dp(8)));

        if (performanceFromSetlist && selectedSetlistIndex >= 0 && selectedSetlistIndex < setlists.size()) {
            Models.Setlist currentSetlist = setlists.get(selectedSetlistIndex);

            Button setlistNameBtn = createOutlineButton("☰ " + currentSetlist.name.toUpperCase());
            setlistNameBtn.setTextSize(17);
            setlistNameBtn.setOnClickListener(v -> showSetlistSelectorInPerformance(v));
            content.addView(setlistNameBtn, marginParams(-1, dp(48), 0, 0, 0, dp(8)));

            if (currentSetlist.currentMusicIndex >= 0
                    && currentSetlist.currentMusicIndex < currentSetlist.bankIds.size()) {

                Models.Bank currentBank = findBankById(currentSetlist.bankIds.get(currentSetlist.currentMusicIndex));

                if (currentBank != null) {
                    TextView currentSceneLabel = createAccentText(
                            (currentSetlist.currentMusicIndex + 1)
                                    + "/"
                                    + currentSetlist.bankIds.size()
                                    + ": "
                                    + currentBank.name.toUpperCase(),
                            14,
                            true
                    );
                    currentSceneLabel.setGravity(Gravity.CENTER);
                    currentSceneLabel.setPadding(0, dp(4), 0, dp(6));
                    content.addView(currentSceneLabel, marginParams(-1, -2, 0, 0, 0, dp(4)));

                    LinearLayout navRow = new LinearLayout(this);
                    navRow.setOrientation(LinearLayout.HORIZONTAL);
                    navRow.setGravity(Gravity.CENTER);

                    Button prevBtn = createOutlineButton(tr("◀ ANTERIOR", "◀ PREVIOUS"));
                    prevBtn.setOnClickListener(v -> {
                        if (currentSetlist.currentMusicIndex > 0) {
                            switchSetlistSong(currentSetlist, currentSetlist.currentMusicIndex - 1);
                        }
                    });

                    Button nextBtn = createOutlineButton(tr("PRÓXIMA ▶", "NEXT ▶"));
                    nextBtn.setOnClickListener(v -> {
                        if (currentSetlist.currentMusicIndex < currentSetlist.bankIds.size() - 1) {
                            switchSetlistSong(currentSetlist, currentSetlist.currentMusicIndex + 1);
                        }
                    });

                    navRow.addView(prevBtn, new LinearLayout.LayoutParams(0, dp(42), 1));
                    navRow.addView(nextBtn, marginParams(0, dp(42), dp(10), 0, 0, 0, 1));
                    content.addView(navRow, marginParams(-1, dp(42), 0, 0, 0, dp(8)));
                }
            }
        } else if (hasSelectedBank()) {
            TextView singleSceneTitle = createAccentText(
                    banks.get(selectedBankIndex).name.toUpperCase(),
                    16,
                    true
            );
            singleSceneTitle.setGravity(Gravity.CENTER);
            content.addView(singleSceneTitle, marginParams(-1, -2, 0, 0, 0, dp(8)));
        }

        LinearLayout midi = new LinearLayout(this);
        midi.setGravity(Gravity.CENTER_VERTICAL);
        midi.setPadding(dp(12), dp(6), dp(12), dp(6));
        midi.setBackground(createPanelBackground(palette.panelBackground, palette.secondaryAccentDark, 14));

        TextView dot = createSecondaryText("●", 14, false);
        dot.setTextColor(midiService.isAnyConnected() ? palette.accent : palette.textSecondary);
        TextView status = createSecondaryText(
                midiService.getCurrentStatusText(englishMode).replace("\n", " | "),
                11,
                true
        );
        status.setPadding(dp(8), 0, 0, 0);

        midi.addView(dot);
        midi.addView(status);
        content.addView(midi, marginParams(-1, -2, 0, 0, 0, dp(8)));

        LinearLayout pads = new LinearLayout(this);
        pads.setOrientation(LinearLayout.VERTICAL);
        addPerformancePads(pads);
        content.addView(pads, new LinearLayout.LayoutParams(-1, 0, 1));

        Button back = createOutlineButton(tr("← VOLTAR PARA EDIÇÃO", "← BACK TO EDITOR"));
        back.setOnClickListener(v -> showEditorMode());
        content.addView(back, marginParams(-1, dp(48), 0, dp(8), 0, 0));

        root.addView(content, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
    }

    private void switchSetlistSong(Models.Setlist setlist, int newIndex) {
        setlist.currentMusicIndex = newIndex;
        Models.Bank nextBank = findBankById(setlist.bankIds.get(newIndex));
        if (nextBank == null) return;

        selectedBankIndex = banks.indexOf(nextBank);
        selectSongScene(nextBank);

        if (autoPreset1 && !nextBank.presets.isEmpty()) {
            activePresetIndex = 0;
            mainHandler.postDelayed(() -> applyPresetOnly(nextBank.presets.get(0)), 90L);
        } else {
            activePresetIndex = -1;
        }
        buildPerformanceScreen();
    }

    private void addPerformancePads(LinearLayout parent) {
        if (!hasSelectedBank()) return;
        Models.Bank bank = banks.get(selectedBankIndex);
        int presetLimit = Math.min(bank.presets.size(), 8);

        for (int i = 0; i < presetLimit; i += 2) {
            boolean hasSecond = i + 1 < presetLimit;
            if (!hasSecond) {
                parent.addView(
                        createPerformancePad(bank.presets.get(i), i),
                        marginParams(-1, dp(88), 0, 0, 0, dp(8))
                );
                continue;
            }
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.addView(createPerformancePad(bank.presets.get(i), i), new LinearLayout.LayoutParams(0, dp(88), 1));
            row.addView(createPerformancePad(bank.presets.get(i + 1), i + 1), marginParams(0, dp(88), dp(10), 0, 0, 0, 1));
            parent.addView(row, marginParams(-1, dp(88), 0, 0, 0, dp(8)));
        }
    }

    private LinearLayout createPerformancePad(Models.Preset preset, int index) {
        boolean active = index == activePresetIndex;

        LinearLayout pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.VERTICAL);
        pad.setGravity(Gravity.CENTER);
        pad.setPadding(dp(8), dp(8), dp(8), dp(8));
        pad.setBackground(createRoundedBackground(
                active ? palette.accent : palette.padBackground,
                active ? palette.accentBright : palette.secondaryAccentDark,
                20,
                active ? 2 : 1
        ));

        TextView presetName = createPrimaryText((index + 1) + ". " + preset.name.toUpperCase(), 15, true);
        presetName.setGravity(Gravity.CENTER);
        presetName.setMaxLines(1);

        TextView parts = createSecondaryText(preset.getShortActivePartsSummary(), 10, false);
        parts.setGravity(Gravity.CENTER);
        parts.setPadding(0, dp(4), 0, 0);

        if (active) {
            presetName.setTextColor(palette.textDark);
            parts.setTextColor(palette.textDark);
        }

        pad.addView(presetName);
        pad.addView(parts);

        pad.setOnClickListener(v -> {
            activePresetIndex = index;
            applyPresetAndRefreshPerformance(banks.get(selectedBankIndex), preset);
        });

        return pad;
    }

    private void applyPresetAndRefreshPerformance(Models.Bank bank, Models.Preset preset) {
        applyPresetOnly(preset);
        buildPerformanceScreen();
    }

    private void applyPresetOnly(Models.Preset preset) {
        midiService.applyPreset(preset, new MidiService.PresetApplyListener() {
            @Override
            public void onPresetApplied(String presetName) {
                Toast.makeText(
                        MainActivity.this,
                        tr("Preset aplicado: ", "Preset applied: ") + presetName,
                        Toast.LENGTH_SHORT
                ).show();
            }

            @Override
            public void onPresetError(String msgPt, String msgEn) {
                Toast.makeText(MainActivity.this, tr(msgPt, msgEn), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void showBluetoothDeviceSelector() {
        requestBluetoothPermissionsAndConnect();
        List<BluetoothDevice> devices = midiService.getPairedBluetoothDevices();
        if (devices.isEmpty()) {
            Toast.makeText(
                    this,
                    tr(
                            "Nenhum dispositivo Bluetooth pareado encontrado. Pareie o adaptador MIDI primeiro.",
                            "No paired Bluetooth devices found. Pair your MIDI adapter first."
                    ),
                    Toast.LENGTH_LONG
            ).show();
            return;
        }

        String[] names = new String[devices.size()];
        for (int i = 0; i < devices.size(); i++) {
            names[i] = midiService.safeBleName(devices.get(i));
        }

        new AlertDialog.Builder(this)
                .setTitle(tr("SELECIONAR BLUETOOTH MIDI", "SELECT BLUETOOTH MIDI"))
                .setItems(names, (dialog, which) -> {
                    BluetoothDevice chosen = devices.get(which);
                    storage.setSavedBleAddress(chosen.getAddress());
                    midiService.connectBluetoothDevice(chosen, true);
                })
                .setNegativeButton(tr("CANCELAR", "CANCEL"), null)
                .show();
    }

    private void requestBluetoothPermissionsAndConnect() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            String[] permissions = {
                    android.Manifest.permission.BLUETOOTH_SCAN,
                    android.Manifest.permission.BLUETOOTH_CONNECT
            };
            boolean allGranted = true;
            for (String p : permissions) {
                if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) {
                    allGranted = false;
                    break;
                }
            }
            if (!allGranted) {
                requestPermissions(permissions, REQUEST_BLUETOOTH_PERMISSIONS);
                return;
            }
        }
        midiService.autoConnectBluetooth(storage.getSavedBleAddress());
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_BLUETOOTH_PERMISSIONS) {
            boolean granted = grantResults.length > 0;
            for (int res : grantResults) {
                if (res != PackageManager.PERMISSION_GRANTED) {
                    granted = false;
                    break;
                }
            }
            if (granted) {
                midiService.autoConnectBluetooth(storage.getSavedBleAddress());
            }
        }
    }

    private void updateMidiStatus(String text, boolean connected) {
        if (tvMidiStatus != null) tvMidiStatus.setText(text);
        if (tvMidiStatusDot != null) tvMidiStatusDot.setTextColor(connected ? palette.accent : palette.textSecondary);
    }

    private void showReadCurrentSceneConfirmation() {
        new AlertDialog.Builder(this)
                .setTitle(tr("LER CENA ATUAL?", "READ CURRENT SCENE?"))
                .setMessage(tr(
                        "O app vai ler o nome e o MIDI da Scene atualmente carregada no JUNO-D.\n\nNenhuma configuração do teclado será alterada.",
                        "The app will read the name and MIDI info of the Scene currently loaded on JUNO-D.\n\nNo keyboard settings will be changed."
                ))
                .setNegativeButton(tr("CANCELAR", "CANCEL"), null)
                .setPositiveButton(tr("LER", "READ"), (dialog, which) -> {
                    midiService.requestCurrentScene(new MidiService.SceneReadListener() {
                        @Override
                        public void onSceneReadSuccess(String sceneName, int bankMsb, int bankLsb, int programChange) {
                            showCurrentSceneResult(sceneName, bankMsb, bankLsb, programChange);
                        }

                        @Override
                        public void onSceneReadError(String msgPt, String msgEn) {
                            Toast.makeText(MainActivity.this, tr(msgPt, msgEn), Toast.LENGTH_LONG).show();
                        }
                    });
                })
                .show();
    }

    private void showCurrentSceneResult(String sceneName, int bankMsb, int bankLsb, int programChange) {
        boolean isUserScene = bankMsb == MidiService.USER_SCENE_BANK_MSB
                && bankLsb == MidiService.USER_SCENE_BANK_LSB;

        String midiDesc = isUserScene
                ? "USER " + (programChange + 1)
                : "MSB " + bankMsb + " / LSB " + bankLsb + " / Program " + (programChange + 1);

        new AlertDialog.Builder(this)
                .setTitle(tr("CENA ATUAL DO JUNO-D", "CURRENT JUNO-D SCENE"))
                .setMessage(
                        tr("Nome lido:\n", "Name read:\n") + sceneName
                                + "\n\nMIDI:\n" + midiDesc
                )
                .setNegativeButton(tr("CANCELAR", "CANCEL"), null)
                .setPositiveButton(tr("ADICIONAR AO APP", "ADD TO APP"),
                        (d, w) -> showAddReadSceneDialog(sceneName, isUserScene ? programChange + 1 : 1))
                .show();
    }

    private void showAddReadSceneDialog(String keyboardSceneName, int detectedSceneNumber) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(8), dp(18), dp(4));

        form.addView(createDialogLabel(tr("NOME DA CENA", "SCENE NAME")));
        EditText inputName = createThemeEditText(tr("Nome da cena", "Scene name"));
        inputName.setText(keyboardSceneName);
        form.addView(inputName);

        TextView sceneLabel = createDialogLabel("USER SCENE MIDI (1 - 128)");
        sceneLabel.setPadding(0, dp(16), 0, dp(6));
        form.addView(sceneLabel);

        EditText inputScene = createThemeEditText("Ex.: 12");
        inputScene.setInputType(InputType.TYPE_CLASS_NUMBER);
        inputScene.setText(String.valueOf(detectedSceneNumber));
        form.addView(inputScene);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(tr("ADICIONAR CENA AO APP", "ADD SCENE TO APP"))
                .setView(form)
                .setNegativeButton(tr("CANCELAR", "CANCEL"), null)
                .setPositiveButton(tr("SALVAR", "SAVE"), null)
                .create();

        dialog.setOnShowListener(listener -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String name = inputName.getText().toString().trim();
            int scene = parseSceneNumber(inputScene.getText().toString());
            if (name.isEmpty()) {
                inputName.setError(tr("Informe um nome.", "Enter a name."));
                return;
            }
            if (scene < 1 || scene > 128) {
                inputScene.setError(tr("Número entre 1 e 128.", "Number between 1 and 128."));
                return;
            }
            Models.Bank bank = new Models.Bank(UUID.randomUUID().toString(), name, scene);
            banks.add(bank);
            storage.sortBanksAlphabetically(banks);
            selectedBankIndex = banks.indexOf(bank);
            activePresetIndex = -1;
            storage.saveBanks(banks);
            configureBankSpinner();
            if (spinnerBanks != null && selectedBankIndex >= 0) {
                spinnerBanks.setSelection(selectedBankIndex);
            }
            dialog.dismiss();
        }));
        dialog.show();
    }

    private void buildSetlistScreen() {
        FrameLayout root = createScreenWithBackground();
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(14), dp(16), dp(20));

        TextView title = createPrimaryText("PLAYLIST MODE", 12, true);
        title.setLetterSpacing(0.10f);
        content.addView(title, marginParams(-1, -2, dp(4), 0, dp(4), dp(8)));

        String selectedPlaylistName = (selectedSetlistIndex >= 0 && selectedSetlistIndex < setlists.size())
                ? setlists.get(selectedSetlistIndex).name.toUpperCase()
                : tr("SELECIONAR PLAYLIST", "SELECT PLAYLIST");

        Button setlistButton = createOutlineButton(selectedPlaylistName + " ▾");
        setlistButton.setTextSize(18);
        setlistButton.setOnClickListener(v -> showSetlistSelector(setlistButton));
        content.addView(setlistButton, marginParams(-1, dp(50), 0, 0, 0, dp(8)));

        Button editSetlistButton = createOutlineButton(tr("✏ EDITAR ESTA PLAYLIST", "✏ EDIT THIS PLAYLIST"));
        editSetlistButton.setTextSize(11);
        editSetlistButton.setOnClickListener(v -> {
            if (selectedSetlistIndex < 0 || selectedSetlistIndex >= setlists.size()) {
                Toast.makeText(this, tr("Selecione uma playlist primeiro.", "Select a playlist first."), Toast.LENGTH_SHORT).show();
                return;
            }
            showEditSetlistScreen();
        });
        content.addView(editSetlistButton, marginParams(-1, dp(40), 0, 0, 0, dp(10)));

        if (selectedSetlistIndex >= 0 && selectedSetlistIndex < setlists.size()) {
            Models.Setlist setlist = setlists.get(selectedSetlistIndex);
            ScrollView scrollScenes = new ScrollView(this);
            LinearLayout sceneList = new LinearLayout(this);
            sceneList.setOrientation(LinearLayout.VERTICAL);

            for (int i = 0; i < setlist.bankIds.size(); i++) {
                final int sceneIndex = i;
                Models.Bank bank = findBankById(setlist.bankIds.get(i));
                if (bank == null) continue;

                Button sceneButton = createOutlineButton((i + 1) + ". " + bank.name.toUpperCase());
                sceneButton.setOnClickListener(v -> {
                    setlist.currentMusicIndex = sceneIndex;
                    selectedBankIndex = banks.indexOf(bank);
                    activePresetIndex = -1;
                    selectSongScene(bank);
                    buildSetlistScreen();
                });

                if (sceneIndex == setlist.currentMusicIndex) {
                    sceneButton.setBackground(createRoundedBackground(palette.accent, palette.accentBright, 18, 2));
                    sceneButton.setTextColor(palette.textDark);
                }
                sceneList.addView(sceneButton, marginParams(-1, dp(48), 0, 0, 0, dp(7)));
            }
            scrollScenes.addView(sceneList);
            content.addView(scrollScenes, new LinearLayout.LayoutParams(-1, 0, 1));
        } else {
            TextView emptyPlaylist = createSecondaryText(
                    tr("Selecione uma playlist para ver as cenas.", "Select a playlist to view scenes."),
                    14,
                    false
            );
            emptyPlaylist.setGravity(Gravity.CENTER);
            emptyPlaylist.setBackground(createPanelBackground(palette.panelBackground, palette.border, 14));
            content.addView(emptyPlaylist, new LinearLayout.LayoutParams(-1, 0, 1));
        }

        Button btnPerformance = createPrimaryActionButton(tr("▶ MODO PERFORMANCE", "▶ PERFORMANCE MODE"));
        btnPerformance.setOnClickListener(v -> {
            if (selectedSetlistIndex < 0 || selectedSetlistIndex >= setlists.size()) {
                Toast.makeText(this, tr("Selecione uma playlist primeiro.", "Select a playlist first."), Toast.LENGTH_SHORT).show();
                return;
            }
            Models.Setlist setlist = setlists.get(selectedSetlistIndex);
            if (setlist.bankIds.isEmpty()) {
                Toast.makeText(this, tr("Adicione pelo menos uma cena à playlist.", "Add at least one scene to the playlist."), Toast.LENGTH_SHORT).show();
                return;
            }
            performanceFromSetlist = true;
            performanceMode = true;
            switchSetlistSong(setlist, 0);
        });
        content.addView(btnPerformance, marginParams(-1, dp(44), 0, dp(8), 0, dp(8)));

        Button back = createOutlineButton(tr("← VOLTAR PARA EDIÇÃO", "← BACK TO EDITOR"));
        back.setOnClickListener(v -> {
            setlistMode = false;
            showEditorMode();
        });
        content.addView(back, marginParams(-1, dp(48), 0, 0, 0, 0));

        root.addView(content, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
    }

    private void showEditSetlistScreen() {
        if (selectedSetlistIndex < 0 || selectedSetlistIndex >= setlists.size()) return;
        Models.Setlist setlist = setlists.get(selectedSetlistIndex);

        FrameLayout root = createScreenWithBackground();
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(14), dp(16), dp(20));

        TextView title = createPrimaryText(tr("EDITAR PLAYLIST", "EDIT PLAYLIST"), 12, true);
        content.addView(title, marginParams(-1, -2, dp(4), 0, dp(4), dp(6)));

        TextView setName = createAccentText(setlist.name.toUpperCase(), 18, true);
        content.addView(setName, marginParams(-1, -2, 0, 0, 0, dp(10)));

        Button addMusicButton = createPrimaryActionButton(tr("+ ADICIONAR CENA", "+ ADD SCENE"));
        addMusicButton.setOnClickListener(v -> showAddMusicToSetlistDialog(setlist));
        content.addView(addMusicButton, marginParams(-1, dp(42), 0, 0, 0, dp(10)));

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);

        for (int i = 0; i < setlist.bankIds.size(); i++) {
            final String bankId = setlist.bankIds.get(i);
            Models.Bank bank = findBankById(bankId);
            if (bank == null) continue;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            Button musicBtn = createOutlineButton((i + 1) + ". " + bank.name.toUpperCase());
            row.addView(musicBtn, new LinearLayout.LayoutParams(0, dp(50), 1));

            Button upBtn = createOutlineButton("▲");
            upBtn.setOnClickListener(v -> {
                setlist.moveBankUp(bankId);
                storage.saveSetlists(setlists, banks);
                showEditSetlistScreen();
            });
            row.addView(upBtn, marginParams(dp(40), dp(50), dp(4), 0, 0, 0));

            Button downBtn = createOutlineButton("▼");
            downBtn.setOnClickListener(v -> {
                setlist.moveBankDown(bankId);
                storage.saveSetlists(setlists, banks);
                showEditSetlistScreen();
            });
            row.addView(downBtn, marginParams(dp(40), dp(50), dp(4), 0, 0, 0));

            Button delBtn = createOutlineButton("✕");
            delBtn.setOnClickListener(v -> {
                setlist.removeBank(bankId);
                storage.saveSetlists(setlists, banks);
                showEditSetlistScreen();
            });
            row.addView(delBtn, marginParams(dp(40), dp(50), dp(4), 0, 0, 0));

            list.addView(row, marginParams(-1, dp(56), 0, 0, 0, dp(8)));
        }

        scroll.addView(list);
        content.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        Button back = createOutlineButton(tr("← VOLTAR PARA PLAYLIST", "← BACK TO PLAYLIST"));
        back.setOnClickListener(v -> buildSetlistScreen());
        content.addView(back, marginParams(-1, dp(48), 0, dp(10), 0, 0));

        root.addView(content, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
    }

    private void showAddMusicToSetlistDialog(Models.Setlist setlist) {
        if (banks.isEmpty()) {
            Toast.makeText(this, tr("Crie uma cena primeiro.", "Create a scene first."), Toast.LENGTH_LONG).show();
            return;
        }
        String[] names = new String[banks.size()];
        for (int i = 0; i < banks.size(); i++) names[i] = banks.get(i).name;

        new AlertDialog.Builder(this)
                .setTitle(tr("ADICIONAR CENA À PLAYLIST", "ADD SCENE TO PLAYLIST"))
                .setItems(names, (dialog, which) -> {
                    setlist.addBank(banks.get(which).id);
                    storage.saveSetlists(setlists, banks);
                    showEditSetlistScreen();
                })
                .setNegativeButton(tr("CANCELAR", "CANCEL"), null)
                .show();
    }

    private void showSetlistSelectorInPerformance(View anchor) {
        if (setlists.isEmpty()) return;
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(6), dp(6), dp(6), dp(6));

        for (int i = 0; i < setlists.size(); i++) {
            final int index = i;
            final Models.Setlist setlist = setlists.get(i);
            Button btn = createOutlineButton(setlist.name.toUpperCase());
            btn.setOnClickListener(v -> {
                selectedSetlistIndex = index;
                if (popup != null) popup.dismiss();
                if (!setlist.bankIds.isEmpty()) {
                    switchSetlistSong(setlist, 0);
                } else {
                    buildPerformanceScreen();
                }
            });
            content.addView(btn, marginParams(-1, dp(50), 0, 0, 0, dp(4)));
        }

        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        popup = new PopupWindow(scroll, anchor.getWidth(), dp(360), true);
        popup.setBackgroundDrawable(createRoundedBackground(palette.panelStrong, palette.secondaryAccentDark, 16, 1));
        popup.setOutsideTouchable(true);
        popup.showAsDropDown(anchor, 0, dp(4));
    }

    private void showSetlistSelector(View anchor) {
        if (setlists.isEmpty()) {
            Toast.makeText(this, tr("Crie pelo menos uma playlist primeiro.", "Create at least one playlist first."), Toast.LENGTH_LONG).show();
            return;
        }
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(6), dp(6), dp(6), dp(6));

        for (int i = 0; i < setlists.size(); i++) {
            final int index = i;
            final Models.Setlist setlist = setlists.get(i);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);

            Button btn = createOutlineButton(setlist.name.toUpperCase());
            btn.setOnClickListener(v -> {
                selectedSetlistIndex = index;
                setlist.currentMusicIndex = -1;
                buildSetlistScreen();
                if (popup != null) popup.dismiss();
            });

            Button del = createOutlineButton("✕");
            del.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setTitle(tr("Excluir Playlist", "Delete Playlist"))
                    .setMessage(tr("Excluir \"" + setlist.name + "\"?", "Delete \"" + setlist.name + "\"?"))
                    .setPositiveButton(tr("Excluir", "Delete"), (d, w) -> {
                        setlists.remove(index);
                        selectedSetlistIndex = -1;
                        storage.saveSetlists(setlists, banks);
                        if (popup != null) popup.dismiss();
                        buildSetlistScreen();
                    })
                    .setNegativeButton(tr("Cancelar", "Cancel"), null)
                    .show());

            row.addView(btn, new LinearLayout.LayoutParams(0, dp(44), 1));
            row.addView(del, marginParams(dp(44), dp(44), dp(6), 0, 0, 0));
            content.addView(row, marginParams(-1, dp(48), 0, 0, 0, dp(4)));
        }

        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        popup = new PopupWindow(scroll, anchor.getWidth(), dp(360), true);
        popup.setBackgroundDrawable(createRoundedBackground(palette.panelStrong, palette.secondaryAccentDark, 16, 1));
        popup.setOutsideTouchable(true);
        popup.showAsDropDown(anchor, 0, dp(4));
    }

    private void showCreatePlaylistDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(8), dp(18), dp(14));

        form.addView(createDialogLabel(tr("NOME DA PLAYLIST", "PLAYLIST NAME")));
        EditText inputName = createThemeEditText(tr("Ex.: Show Sábado", "e.g. Saturday Gig"));
        form.addView(inputName);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(tr("CRIAR PLAYLIST", "CREATE PLAYLIST"))
                .setView(form)
                .setNegativeButton(tr("CANCELAR", "CANCEL"), null)
                .setPositiveButton(tr("CRIAR", "CREATE"), null)
                .create();

        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String name = inputName.getText().toString().trim();
            if (name.isEmpty()) {
                inputName.setError(tr("Informe um nome.", "Enter a name."));
                return;
            }
            Models.Setlist playlist = new Models.Setlist(name);
            setlists.add(playlist);
            storage.saveSetlists(setlists, banks);
            selectedSetlistIndex = setlists.size() - 1;
            dialog.dismiss();
            setlistMode = true;
            buildSetlistScreen();
        }));
        dialog.show();
    }

    private void showCreateBankDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(8), dp(18), dp(4));

        form.addView(createDialogLabel(tr("NOME DA CENA", "SCENE NAME")));
        EditText inputName = createThemeEditText("Ex.: Enjoy the Silence");
        form.addView(inputName);

        TextView label = createDialogLabel("USER SCENE (1 - 128)");
        label.setPadding(0, dp(16), 0, dp(6));
        form.addView(label);

        EditText inputScene = createThemeEditText("1");
        inputScene.setInputType(InputType.TYPE_CLASS_NUMBER);
        inputScene.setText("1");
        form.addView(inputScene);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(tr("NOVA CENA", "NEW SCENE"))
                .setView(form)
                .setNegativeButton(tr("CANCELAR", "CANCEL"), null)
                .setPositiveButton(tr("CRIAR", "CREATE"), null)
                .create();

        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(x -> {
            String name = inputName.getText().toString().trim();
            int scene = parseSceneNumber(inputScene.getText().toString());
            if (name.isEmpty()) {
                inputName.setError(tr("Informe um nome.", "Enter a name."));
                return;
            }
            if (scene < 1 || scene > 128) {
                inputScene.setError(tr("Número entre 1 e 128.", "Number between 1 and 128."));
                return;
            }
            Models.Bank bank = new Models.Bank(UUID.randomUUID().toString(), name, scene);
            banks.add(bank);
            storage.sortBanksAlphabetically(banks);
            selectedBankIndex = banks.indexOf(bank);
            activePresetIndex = -1;
            storage.saveBanks(banks);
            configureBankSpinner();
            if (spinnerBanks != null && selectedBankIndex >= 0) spinnerBanks.setSelection(selectedBankIndex);
            dialog.dismiss();
        }));
        dialog.show();
    }

    private void showEditBankDialog() {
        if (!hasSelectedBank()) return;
        final Models.Bank bank = banks.get(selectedBankIndex);

        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(8), dp(18), dp(4));

        form.addView(createDialogLabel(tr("NOME DA CENA", "SCENE NAME")));
        EditText inputName = createThemeEditText(tr("Nome da cena", "Scene name"));
        inputName.setText(bank.name);
        form.addView(inputName);

        TextView midiLabel = createDialogLabel("USER SCENE MIDI (1 - 128)");
        midiLabel.setPadding(0, dp(16), 0, dp(6));
        form.addView(midiLabel);

        EditText inputScene = createThemeEditText("12");
        inputScene.setInputType(InputType.TYPE_CLASS_NUMBER);
        inputScene.setText(String.valueOf(bank.scene));
        form.addView(inputScene);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(tr("EDITAR CENA", "EDIT SCENE"))
                .setView(form)
                .setNegativeButton(tr("CANCELAR", "CANCEL"), null)
                .setPositiveButton(tr("SALVAR", "SAVE"), null)
                .create();

        dialog.setOnShowListener(listener -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String name = inputName.getText().toString().trim();
            int scene = parseSceneNumber(inputScene.getText().toString());
            if (name.isEmpty()) {
                inputName.setError(tr("Informe um nome.", "Enter a name."));
                return;
            }
            if (scene < 1 || scene > 128) {
                inputScene.setError(tr("Número entre 1 e 128.", "Number between 1 and 128."));
                return;
            }
            bank.name = name;
            bank.scene = scene;
            storage.sortBanksAlphabetically(banks);
            selectedBankIndex = banks.indexOf(bank);
            storage.saveBanks(banks);
            configureBankSpinner();
            if (spinnerBanks != null && selectedBankIndex >= 0) spinnerBanks.setSelection(selectedBankIndex);
            dialog.dismiss();
        }));
        dialog.show();
    }

    private void showDeleteBankDialog() {
        if (!hasSelectedBank()) return;
        new AlertDialog.Builder(this)
                .setTitle(tr("EXCLUIR CENA?", "DELETE SCENE?"))
                .setMessage(tr("A cena e seus presets serão apagados.", "The scene and its presets will be deleted."))
                .setNegativeButton(tr("CANCELAR", "CANCEL"), null)
                .setPositiveButton(tr("EXCLUIR", "DELETE"), (d, w) -> {
                    banks.remove(selectedBankIndex);
                    selectedBankIndex = -1;
                    activePresetIndex = -1;
                    storage.saveBanks(banks);
                    configureBankSpinner();
                })
                .show();
    }

    private void showDeletePresetDialog(Models.Preset preset, int presetIndex) {
        if (!hasSelectedBank()) return;
        new AlertDialog.Builder(this)
                .setTitle(tr("EXCLUIR PRESET?", "DELETE PRESET?"))
                .setMessage(tr("Excluir \"" + preset.name + "\"?", "Delete \"" + preset.name + "\"?"))
                .setNegativeButton(tr("CANCELAR", "CANCEL"), null)
                .setPositiveButton(tr("EXCLUIR", "DELETE"), (d, w) -> {
                    Models.Bank bank = banks.get(selectedBankIndex);
                    if (presetIndex >= 0 && presetIndex < bank.presets.size()) {
                        bank.presets.remove(presetIndex);
                        storage.saveBanks(banks);
                        refreshPresetList();
                    }
                })
                .show();
    }

    private void showPresetEditor(Models.Preset preset, int index) {
        boolean editing = preset != null;
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(8), dp(18), dp(14));

        EditText inputName = createThemeEditText(tr("Nome do preset", "Preset name"));
        if (editing) inputName.setText(preset.name);

        form.addView(createDialogLabel(tr("NOME DO PRESET", "PRESET NAME")));
        form.addView(inputName);
        form.addView(createDialogLabel(tr("PARTS ATIVAS", "ACTIVE PARTS")), marginParams(-1, -2, 0, dp(16), 0, dp(4)));

        boolean[] states = new boolean[8];
        if (editing) {
            System.arraycopy(preset.partStates, 0, states, 0, 8);
        } else {
            states[0] = true;
        }

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        for (int row = 0; row < 4; row++) {
            LinearLayout line = new LinearLayout(this);
            for (int col = 0; col < 2; col++) {
                final int partIndex = row * 2 + col;
                Button button = createPartButton(partIndex, states[partIndex]);
                button.setOnClickListener(v -> {
                    states[partIndex] = !states[partIndex];
                    updatePartButton(button, partIndex, states[partIndex]);
                });
                line.addView(button, marginParams(0, dp(54), col == 1 ? dp(8) : 0, dp(4), 0, dp(4), 1));
            }
            grid.addView(line);
        }
        form.addView(grid);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(editing ? tr("EDITAR PRESET", "EDIT PRESET") : tr("NOVO PRESET", "NEW PRESET"))
                .setView(form)
                .setNegativeButton(tr("CANCELAR", "CANCEL"), null)
                .setPositiveButton(tr("SALVAR", "SAVE"), null)
                .create();

        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(x -> {
            String name = inputName.getText().toString().trim();
            if (name.isEmpty()) {
                inputName.setError(tr("Informe um nome.", "Enter a name."));
                return;
            }
            if (!hasSelectedBank()) return;
            if (editing) {
                preset.name = name;
                System.arraycopy(states, 0, preset.partStates, 0, 8);
            } else {
                banks.get(selectedBankIndex).presets.add(new Models.Preset(name, 1, states));
            }
            storage.saveBanks(banks);
            refreshPresetList();
            dialog.dismiss();
        }));
        dialog.show();
    }

    private void selectSongScene(Models.Bank bank) {
        if (bank != null) midiService.sendUserScene(bank.scene);
    }

    private void configureBankSpinner() {
        if (spinnerBanks == null) return;
        List<String> names = new ArrayList<>();
        for (Models.Bank bank : banks) names.add(bank.name);
        if (names.isEmpty()) names.add(tr("Nenhuma cena criada", "No scenes created"));

        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, names) {
            @Override
            public View getView(int position, View convertView, android.view.ViewGroup parent) {
                TextView tv = (TextView) super.getView(position, convertView, parent);
                tv.setTextColor(selectedTheme == THEME_STANDARD_DARK ? Color.WHITE : Color.BLACK);
                tv.setTextSize(16);
                tv.setTypeface(Typeface.DEFAULT_BOLD);
                tv.setGravity(Gravity.CENTER);
                return tv;
            }

            @Override
            public View getDropDownView(int position, View convertView, android.view.ViewGroup parent) {
                TextView tv = (TextView) super.getDropDownView(position, convertView, parent);
                boolean dark = selectedTheme == THEME_STANDARD_DARK;
                tv.setTextColor(dark ? Color.WHITE : Color.BLACK);
                tv.setBackgroundColor(dark ? Color.rgb(18, 18, 18) : Color.WHITE);
                tv.setTextSize(16);
                tv.setTypeface(Typeface.DEFAULT_BOLD);
                tv.setGravity(Gravity.CENTER);
                tv.setPadding(dp(16), dp(12), dp(16), dp(12));
                return tv;
            }
        };

        spinnerBanks.setAdapter(adapter);
        spinnerBanks.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedBankIndex = banks.isEmpty() ? -1 : position;
                if (hasSelectedBank()) selectSongScene(banks.get(selectedBankIndex));
                refreshPresetList();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
                selectedBankIndex = -1;
                refreshPresetList();
            }
        });

        if (banks.isEmpty()) {
            selectedBankIndex = -1;
            spinnerBanks.setEnabled(false);
        } else {
            spinnerBanks.setEnabled(true);
            if (!hasSelectedBank()) selectedBankIndex = 0;
            spinnerBanks.setSelection(selectedBankIndex);
        }
        refreshPresetList();
    }

    private void refreshPresetList() {
        if (layoutPresets == null) return;
        layoutPresets.removeAllViews();

        boolean selected = hasSelectedBank();
        btnNewPreset.setEnabled(selected);
        btnDeleteBank.setEnabled(selected);

        if (!selected) {
            tvEmptyPresets.setText(tr("Crie uma cena para começar.", "Create a scene to start."));
            tvEmptyPresets.setVisibility(View.VISIBLE);
            return;
        }

        Models.Bank bank = banks.get(selectedBankIndex);
        if (bank.presets.isEmpty()) {
            tvEmptyPresets.setText(tr("NENHUM PRESET CRIADO", "NO PRESETS CREATED"));
            tvEmptyPresets.setVisibility(View.VISIBLE);
            return;
        }

        tvEmptyPresets.setVisibility(View.GONE);
        for (int i = 0; i < bank.presets.size(); i++) {
            addPresetCard(bank, bank.presets.get(i), i);
        }
    }

    private Models.Bank findBankById(String bankId) {
        if (bankId == null || bankId.isEmpty()) return null;
        for (Models.Bank bank : banks) {
            if (bankId.equals(bank.id)) return bank;
        }
        return null;
    }

    private int parseSceneNumber(String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private TextView createDialogLabel(String text) {
        return createSecondaryText(text, 11, true);
    }

    private TextView createPrimaryText(String text, float size, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(palette.textPrimary);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        return view;
    }

    private TextView createSecondaryText(String text, float size, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(palette.textSecondary);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        return view;
    }

    private TextView createAccentText(String text, float size, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(palette.accent);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        return view;
    }

    private Button createToggleButton(String text, boolean active) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setSingleLine(true);
        button.setTextSize(9);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(4), 0, dp(4), 0);

        if (active) {
            button.setTextColor(Color.WHITE);
            button.setBackground(createRaisedBackground(palette.accent, palette.accentBright, palette.accentDark, 16));
        } else {
            button.setTextColor(palette.accent);
            button.setBackground(createDarkRaisedBackground(palette.panelBackground, palette.accentDark, palette.accent, 16));
        }
        return button;
    }

    private Button createPrimaryActionButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(12);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextColor(palette.textDark);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(10), 0, dp(10), 0);
        button.setBackground(createRaisedBackground(palette.accent, palette.accentBright, palette.accentDark, 18));
        return button;
    }

    private Button createOutlineButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(12);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextColor(palette.secondaryAccent);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(10), 0, dp(10), 0);
        button.setBackground(createDarkRaisedBackground(palette.panelStrong, palette.secondaryAccentDark, palette.secondaryAccent, 18));
        return button;
    }

    private EditText createThemeEditText(String hint) {
        EditText editText = new EditText(this);
        editText.setHint(hint);
        editText.setTextColor(palette.textPrimary);
        editText.setHintTextColor(palette.textSecondary);
        editText.setSingleLine(true);
        editText.setBackground(createRoundedBackground(palette.panelStrong, palette.secondaryAccentDark, 12, 1));
        return editText;
    }

    private Button createPartButton(int index, boolean enabled) {
        Button button = new Button(this);
        button.setAllCaps(false);
        updatePartButton(button, index, enabled);
        return button;
    }

    private void updatePartButton(Button button, int index, boolean enabled) {
        button.setText("PART " + (index + 1) + "\n" + (enabled ? "ON" : "OFF"));
        button.setTextSize(12);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER);
        if (enabled) {
            button.setTextColor(palette.textDark);
            button.setBackground(createRaisedBackground(palette.accent, palette.accentBright, palette.accentDark, 16));
        } else {
            button.setTextColor(palette.secondaryAccent);
            button.setBackground(createDarkRaisedBackground(palette.partOff, palette.secondaryAccentDark, palette.secondaryAccent, 16));
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams marginParams(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(l, t, r, b);
        return p;
    }

    private LinearLayout.LayoutParams marginParams(int w, int h, int l, int t, int r, int b, float weight) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h, weight);
        p.setMargins(l, t, r, b);
        return p;
    }

    private GradientDrawable createRaisedBackground(int center, int top, int bottom, int radiusDp) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {
                        Color.argb(175, Color.red(top), Color.green(top), Color.blue(top)),
                        Color.argb(175, Color.red(center), Color.green(center), Color.blue(center)),
                        Color.argb(175, Color.red(bottom), Color.green(bottom), Color.blue(bottom))
                }
        );
        d.setCornerRadius(dp(radiusDp));
        d.setStroke(dp(1), top);
        return d;
    }

    private GradientDrawable createDarkRaisedBackground(int center, int border, int highlight, int radiusDp) {
        int u = Color.argb(170, Color.red(center), Color.green(center), Color.blue(center));
        int l = Color.argb(180, Math.max(0, Color.red(center) - 8), Math.max(0, Color.green(center) - 8), Math.max(0, Color.blue(center) - 8));
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {u, l});
        d.setCornerRadius(dp(radiusDp));
        d.setStroke(dp(1), border);
        return d;
    }

    private GradientDrawable createPanelBackground(int fill, int stroke, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.argb(180, Color.red(fill), Color.green(fill), Color.blue(fill)));
        d.setCornerRadius(dp(radius));
        d.setStroke(dp(1), stroke);
        return d;
    }

    private GradientDrawable createRoundedBackground(int fill, int stroke, int radius, int width) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(radius));
        if (width > 0) d.setStroke(dp(width), stroke);
        return d;
    }

    private void buildKeyboardSetupScreen() {
        setupScreenVisible = true;
        performanceMode = false;
        setlistMode = false;
        applyPerformanceWindowFlags(false);

        FrameLayout root = createScreenWithBackground();
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(14), dp(16), dp(24));
        scroll.addView(content);

        LinearLayout prefCard = new LinearLayout(this);
        prefCard.setOrientation(LinearLayout.VERTICAL);
        prefCard.setPadding(dp(14), dp(10), dp(14), dp(12));
        prefCard.setBackground(createPanelBackground(palette.panelBackground, palette.border, 14));
        prefCard.addView(createSecondaryText(tr("APARÊNCIA E IDIOMA", "APPEARANCE & LANGUAGE"), 10, true), marginParams(-1, -2, 0, 0, 0, dp(8)));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button white = createToggleButton(tr("TEMA CLARO", "LIGHT THEME"), selectedTheme == THEME_STANDARD_WHITE);
        Button dark = createToggleButton(tr("TEMA ESCURO", "DARK THEME"), selectedTheme == THEME_STANDARD_DARK);
        Button english = createToggleButton("ENGLISH", englishMode);
        white.setOnClickListener(v -> selectTheme(THEME_STANDARD_WHITE));
        dark.setOnClickListener(v -> selectTheme(THEME_STANDARD_DARK));
        english.setOnClickListener(v -> toggleEnglishMode());
        row.addView(white, new LinearLayout.LayoutParams(0, dp(36), 1));
        row.addView(dark, marginParams(0, dp(36), dp(6), 0, 0, 0, 1));
        row.addView(english, marginParams(0, dp(36), dp(6), 0, 0, 0, 1));
        prefCard.addView(row);
        content.addView(prefCard, marginParams(-1, -2, 0, 0, 0, dp(10)));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(18), dp(12), dp(18), dp(12));
        header.setBackground(createPanelBackground(palette.panelBackground, palette.border, 16));
        TextView brand = createPrimaryText("LiveStage", 32, true);
        brand.setTextColor(palette.accent);
        header.addView(brand);
        header.addView(createSecondaryText(tr("SELECIONE O MODELO DO SEU TECLADO", "SELECT YOUR KEYBOARD MODEL"), 11, true));
        content.addView(header, marginParams(-1, -2, 0, 0, 0, dp(10)));

        for (Models.KeyboardProfile kp : Models.getSupportedKeyboards()) {
            boolean cur = selectedKeyboard != null && selectedKeyboard.id.equals(kp.id);
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(dp(16), dp(12), dp(16), dp(12));
            item.setClickable(true);
            item.setBackground(createRoundedBackground(cur ? palette.panelStrong : palette.panelBackground, cur ? palette.accent : palette.border, 14, cur ? 2 : 1));
            TextView nameView = createPrimaryText((cur ? "✔ " : "") + kp.displayName, 16, true);
            if (cur) nameView.setTextColor(palette.accent);
            item.addView(nameView);
            item.addView(createSecondaryText(tr(kp.subtitlePt, kp.subtitleEn), 11, false));
            item.setOnClickListener(v -> {
                selectedKeyboard = kp;
                storage.setSelectedKeyboardId(kp.id);
                midiService.setKeyboardProfile(kp);
                setupScreenVisible = false;
                buildMainScreen();
            });
            content.addView(item, marginParams(-1, -2, 0, 0, 0, dp(8)));
        }
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
    }

}
