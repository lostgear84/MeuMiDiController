package com.erickwmiguel.livestage.junod;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.KeyEvent;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public class StorageManager {
    private static final String PREFS_NAME = "juno_d6_midi_prefs";
    private static final String KEY_BANKS_JSON = "banks_json";
    private static final String KEY_SETLISTS_JSON = "setlists_json";
    private static final String KEY_SELECTED_THEME = "selected_theme";
    private static final String KEY_ENGLISH_MODE = "english_mode";
    private static final String KEY_AUTO_PRESET_1 = "auto_preset_1";
    private static final String KEY_BLE_ADDRESS = "ble_device_address";
    private static final String KEY_PEDAL_LEFT = "pedal_btn_left";
    private static final String KEY_PEDAL_RIGHT = "pedal_btn_right";
    private static final String KEY_PEDAL_MODE = "pedal_2btn_mode";

    private final SharedPreferences prefs;

    public StorageManager(Context context) {
        this.prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public int getSelectedTheme() {
        int theme = prefs.getInt(KEY_SELECTED_THEME, 0);
        return (theme == 0 || theme == 1) ? theme : 0;
    }

    public void setSelectedTheme(int theme) {
        prefs.edit().putInt(KEY_SELECTED_THEME, theme).apply();
    }

    public boolean isEnglishMode() {
        return prefs.getBoolean(KEY_ENGLISH_MODE, false);
    }

    public void setEnglishMode(boolean enabled) {
        prefs.edit().putBoolean(KEY_ENGLISH_MODE, enabled).apply();
    }

    public boolean isAutoPreset1() {
        return prefs.getBoolean(KEY_AUTO_PRESET_1, true);
    }

    public void setAutoPreset1(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_PRESET_1, enabled).apply();
    }

    public String getSavedBleAddress() {
        return prefs.getString(KEY_BLE_ADDRESS, null);
    }

    public void setSavedBleAddress(String address) {
        prefs.edit().putString(KEY_BLE_ADDRESS, address).apply();
    }

    public int getPedalLeftKey() {
        return prefs.getInt(KEY_PEDAL_LEFT, KeyEvent.KEYCODE_PAGE_UP);
    }

    public int getPedalRightKey() {
        return prefs.getInt(KEY_PEDAL_RIGHT, KeyEvent.KEYCODE_PAGE_DOWN);
    }

    public void setPedalKeys(int leftKey, int rightKey) {
        prefs.edit()
                .putInt(KEY_PEDAL_LEFT, leftKey)
                .putInt(KEY_PEDAL_RIGHT, rightKey)
                .apply();
    }

    public int getPedalMode() {
        return prefs.getInt(KEY_PEDAL_MODE, 0);
    }

    public void setPedalMode(int mode) {
        prefs.edit().putInt(KEY_PEDAL_MODE, mode).apply();
    }

    public void sortBanksAlphabetically(List<Models.Bank> banks) {
        Collections.sort(banks, new Comparator<Models.Bank>() {
            @Override
            public int compare(Models.Bank first, Models.Bank second) {
                return first.name.compareToIgnoreCase(second.name);
            }
        });
    }

    public void saveBanks(List<Models.Bank> banks) {
        JSONArray array = serializeBanks(banks);
        if (array != null) {
            prefs.edit().putString(KEY_BANKS_JSON, array.toString()).apply();
        }
    }

    public void loadBanks(List<Models.Bank> banks) {
        banks.clear();
        String saved = prefs.getString(KEY_BANKS_JSON, null);
        if (saved == null || saved.trim().isEmpty()) return;
        try {
            parseBanksArray(new JSONArray(saved), banks);
            sortBanksAlphabetically(banks);
        } catch (JSONException ignored) {
            banks.clear();
        }
    }

    public void saveSetlists(List<Models.Setlist> setlists, List<Models.Bank> banks) {
        JSONArray array = serializeSetlists(setlists, banks);
        if (array != null) {
            prefs.edit().putString(KEY_SETLISTS_JSON, array.toString()).apply();
        }
    }

    public void loadSetlists(List<Models.Setlist> setlists, List<Models.Bank> banks) {
        setlists.clear();
        String saved = prefs.getString(KEY_SETLISTS_JSON, null);
        if (saved == null || saved.trim().isEmpty()) return;
        try {
            parseSetlistsArray(new JSONArray(saved), setlists, banks);
        } catch (JSONException ignored) {
            setlists.clear();
        }
    }

    public String exportBackupJson(List<Models.Bank> banks, List<Models.Setlist> setlists) {
        try {
            JSONObject root = new JSONObject();
            root.put("app", "LiveStage_JUNO_D");
            root.put("version", 2);
            root.put("timestamp", System.currentTimeMillis());
            root.put("banks", serializeBanks(banks));
            root.put("setlists", serializeSetlists(setlists, banks));
            return root.toString(2);
        } catch (JSONException e) {
            return null;
        }
    }

    public boolean importBackupJson(
            String jsonContent,
            List<Models.Bank> targetBanks,
            List<Models.Setlist> targetSetlists
    ) {
        if (jsonContent == null || jsonContent.trim().isEmpty()) return false;
        try {
            String trimmed = jsonContent.trim();
            if (trimmed.startsWith("[")) {
                parseBanksArray(new JSONArray(trimmed), targetBanks);
                sortBanksAlphabetically(targetBanks);
                saveBanks(targetBanks);
                return true;
            }

            JSONObject root = new JSONObject(trimmed);
            JSONArray banksArr = root.optJSONArray("banks");
            if (banksArr == null) return false;

            targetBanks.clear();
            targetSetlists.clear();

            parseBanksArray(banksArr, targetBanks);
            sortBanksAlphabetically(targetBanks);

            JSONArray setlistsArr = root.optJSONArray("setlists");
            if (setlistsArr != null) {
                parseSetlistsArray(setlistsArr, targetSetlists, targetBanks);
            }

            saveBanks(targetBanks);
            saveSetlists(targetSetlists, targetBanks);
            return true;
        } catch (JSONException e) {
            return false;
        }
    }

    private JSONArray serializeBanks(List<Models.Bank> banks) {
        JSONArray array = new JSONArray();
        try {
            for (Models.Bank bank : banks) {
                JSONObject object = new JSONObject();
                object.put("id", bank.id);
                object.put("name", bank.name);
                object.put("scene", bank.scene);

                JSONArray presets = new JSONArray();
                for (Models.Preset preset : bank.presets) {
                    JSONObject presetObject = new JSONObject();
                    presetObject.put("name", preset.name);
                    presetObject.put("scene", preset.scene);

                    JSONArray states = new JSONArray();
                    for (boolean state : preset.partStates) {
                        states.put(state);
                    }
                    presetObject.put("partStates", states);
                    presets.put(presetObject);
                }
                object.put("presets", presets);
                array.put(object);
            }
        } catch (JSONException ignored) {
            return null;
        }
        return array;
    }

    private void parseBanksArray(JSONArray array, List<Models.Bank> outBanks) throws JSONException {
        for (int i = 0; i < array.length(); i++) {
            JSONObject object = array.getJSONObject(i);
            int scene = object.optInt("scene", 1);

            Models.Bank bank = new Models.Bank(
                    object.optString("id", UUID.randomUUID().toString()),
                    object.optString("name", "Unnamed Scene"),
                    scene
            );

            JSONArray presets = object.optJSONArray("presets");
            if (presets != null) {
                for (int j = 0; j < presets.length(); j++) {
                    JSONObject presetObject = presets.getJSONObject(j);
                    boolean[] states = new boolean[8];
                    JSONArray values = presetObject.optJSONArray("partStates");

                    if (values != null) {
                        for (int k = 0; k < 8 && k < values.length(); k++) {
                            states[k] = values.optBoolean(k, false);
                        }
                    }

                    bank.presets.add(new Models.Preset(
                            presetObject.optString("name", "Unnamed Preset"),
                            presetObject.optInt("scene", 1),
                            states
                    ));
                }
            }
            outBanks.add(bank);
        }
    }

    private JSONArray serializeSetlists(List<Models.Setlist> setlists, List<Models.Bank> banks) {
        JSONArray array = new JSONArray();
        try {
            for (Models.Setlist setlist : setlists) {
                JSONObject object = new JSONObject();
                object.put("name", setlist.name);

                JSONArray musicOrder = new JSONArray();
                for (String bankId : setlist.bankIds) {
                    if (findBankById(banks, bankId) != null) {
                        musicOrder.put(bankId);
                    }
                }
                object.put("musicOrder", musicOrder);
                array.put(object);
            }
        } catch (JSONException ignored) {
            return null;
        }
        return array;
    }

    private void parseSetlistsArray(
            JSONArray array,
            List<Models.Setlist> outSetlists,
            List<Models.Bank> banks
    ) throws JSONException {
        for (int i = 0; i < array.length(); i++) {
            JSONObject object = array.getJSONObject(i);
            String name = object.optString("name", "Unnamed Playlist");
            Models.Setlist setlist = new Models.Setlist(name);

            JSONArray musicOrder = object.optJSONArray("musicOrder");
            if (musicOrder != null) {
                for (int j = 0; j < musicOrder.length(); j++) {
                    String bankId = musicOrder.optString(j, null);
                    if (bankId != null && findBankById(banks, bankId) != null) {
                        setlist.addBank(bankId);
                    }
                }
            }
            outSetlists.add(setlist);
        }
    }

    private Models.Bank findBankById(List<Models.Bank> banks, String bankId) {
        if (bankId == null) return null;
        for (Models.Bank b : banks) {
            if (bankId.equals(b.id)) return b;
        }
        return null;
    }
}
