package com.erickwmiguel.livestage.junod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Models {

    public static class KeyboardProfile {
        public final String id;
        public final String displayName;
        public final String shortBadge;
        public final int bankMsb;
        public final int bankLsb;
        public final int midiChannel;
        public final boolean rolandJunoDSysEx;
        public final String subtitlePt;
        public final String subtitleEn;

        public KeyboardProfile(
                String id, String displayName, String shortBadge,
                int bankMsb, int bankLsb, int midiChannel,
                boolean rolandJunoDSysEx, String subtitlePt, String subtitleEn
        ) {
            this.id = id;
            this.displayName = displayName;
            this.shortBadge = shortBadge;
            this.bankMsb = bankMsb;
            this.bankLsb = bankLsb;
            this.midiChannel = midiChannel;
            this.rolandJunoDSysEx = rolandJunoDSysEx;
            this.subtitlePt = subtitlePt;
            this.subtitleEn = subtitleEn;
        }
    }

    public static List<KeyboardProfile> getSupportedKeyboards() {
        List<KeyboardProfile> list = new ArrayList<>();
        list.add(new KeyboardProfile(
                "juno_d", "JUNO-D (D6 / D7 / D8)", "JUNO-D",
                85, 0, 15, true,
                "User Scenes (MSB 85 / Ch 16) + Controle SysEx de 8 Parts",
                "User Scenes (MSB 85 / Ch 16) + 8-Part SysEx Control"
        ));
        list.add(new KeyboardProfile(
                "fantom_zencore", "FANTOM / FANTOM EX (ZEN-Core)", "FANTOM ZEN-CORE",
                85, 0, 15, false,
                "Scene Select (MSB 85 / LSB 0 / Ch 16) + Zones 1-8",
                "Scene Select (MSB 85 / LSB 0 / Ch 16) + Zones 1-8"
        ));
        list.add(new KeyboardProfile(
                "fantom_0", "FANTOM-0 (06 / 07 / 08)", "FANTOM-0",
                85, 0, 15, false,
                "Scene Select (MSB 85 / LSB 0 / Ch 16) + Zones 1-8",
                "Scene Select (MSB 85 / LSB 0 / Ch 16) + Zones 1-8"
        ));
        list.add(new KeyboardProfile(
                "jupiter_x", "JUPITER-X / JUPITER-Xm (ZEN-Core)", "JUPITER-X / Xm",
                85, 0, 15, false,
                "Scene Select (MSB 85 / LSB 0 / Ch 16) + Parts 1-5",
                "Scene Select (MSB 85 / LSB 0 / Ch 16) + Parts 1-5"
        ));
        list.add(new KeyboardProfile(
                "jupiter_80_50", "JUPITER-80 / JUPITER-50", "JUPITER-80 / 50",
                85, 0, 15, false,
                "Registration Select (MSB 85 / LSB 0 / Ch 16)",
                "Registration Select (MSB 85 / LSB 0 / Ch 16)"
        ));
        list.add(new KeyboardProfile(
                "xps_60", "Roland XPS-60 (ZEN-Core)", "XPS-60",
                85, 0, 15, true,
                "User Scenes (MSB 85 / Ch 16) + Controle de 8 Parts",
                "User Scenes (MSB 85 / Ch 16) + 8-Part Control"
        ));
        list.add(new KeyboardProfile(
                "xps_10_30", "Roland XPS-10 / XPS-30", "XPS-10 / 30",
                85, 0, 15, false,
                "Performance Mode (MSB 85 / LSB 0 / Ch 16)",
                "Performance Mode (MSB 85 / LSB 0 / Ch 16)"
        ));
        list.add(new KeyboardProfile(
                "gokeys", "Roland GO:KEYS (3 / 5 / 61K)", "GO:KEYS",
                85, 0, 15, false,
                "Scene / Tone Select (MSB 85 / LSB 0 / Ch 16)",
                "Scene / Tone Select (MSB 85 / LSB 0 / Ch 16)"
        ));
        list.add(new KeyboardProfile(
                "juno_ds", "JUNO-DS (61 / 76 / 88)", "JUNO-DS",
                85, 0, 15, false,
                "Performance Mode (MSB 85 / LSB 0 / Ch 16)",
                "Performance Mode (MSB 85 / LSB 0 / Ch 16)"
        ));
        list.add(new KeyboardProfile(
                "yamaha_modx", "Yamaha MODX / MONTAGE", "MODX / MONTAGE",
                63, 0, 0, false,
                "Live Set / Performance (MSB 63 / LSB 0 / Ch 1)",
                "Live Set / Performance (MSB 63 / LSB 0 / Ch 1)"
        ));
        list.add(new KeyboardProfile(
                "korg_krome", "Korg KROME / KROSS / Nautilus", "KORG WORKSTATION",
                0, 0, 0, false,
                "Combi / Set List Program Change (MSB 0 / Ch 1)",
                "Combi / Set List Program Change (MSB 0 / Ch 1)"
        ));
        list.add(new KeyboardProfile(
                "nord_stage", "Nord Stage / Electro", "NORD STAGE",
                0, 0, 0, false,
                "Program Change Direto (Bank 0 / Ch 1)",
                "Direct Program Change (Bank 0 / Ch 1)"
        ));
        list.add(new KeyboardProfile(
                "generic_midi", "Teclado MIDI Genérico (GM / Custom)", "GENERIC MIDI",
                0, 0, 0, false,
                "Bank Select MSB 0 / LSB 0 + Program Change (Ch 1)",
                "Bank Select MSB 0 / LSB 0 + Program Change (Ch 1)"
        ));
        return list;
    }

    public static KeyboardProfile findKeyboardById(String id) {
        List<KeyboardProfile> list = getSupportedKeyboards();
        if (id != null) {
            for (KeyboardProfile kp : list) {
                if (kp.id.equals(id)) return kp;
            }
        }
        return list.get(0);
    }

    public static class ThemePalette {
        public final int backgroundImageResId;
        public final int background;
        public final int screenOverlay;
        public final int panelBackground;
        public final int panelStrong;
        public final int padBackground;
        public final int accent;
        public final int accentBright;
        public final int accentDark;
        public final int textPrimary;
        public final int textSecondary;
        public final int textDark;
        public final int border;
        public final int partOff;
        public final int secondaryAccent;
        public final int secondaryAccentDark;
        public final int activeSecondaryText;

        public ThemePalette(
                int image, int background, int screenOverlay, int panelBackground,
                int panelStrong, int padBackground, int accent, int accentBright,
                int accentDark, int textPrimary, int textSecondary, int textDark,
                int border, int partOff, int secondaryAccent, int secondaryAccentDark,
                int activeSecondaryText
        ) {
            this.backgroundImageResId = image;
            this.background = background;
            this.screenOverlay = screenOverlay;
            this.panelBackground = panelBackground;
            this.panelStrong = panelStrong;
            this.padBackground = padBackground;
            this.accent = accent;
            this.accentBright = accentBright;
            this.accentDark = accentDark;
            this.textPrimary = textPrimary;
            this.textSecondary = textSecondary;
            this.textDark = textDark;
            this.border = border;
            this.partOff = partOff;
            this.secondaryAccent = secondaryAccent;
            this.secondaryAccentDark = secondaryAccentDark;
            this.activeSecondaryText = activeSecondaryText;
        }
    }

    public static class Bank {
        public final String id;
        public String name;
        public int scene;
        public final List<Preset> presets = new ArrayList<>();

        public Bank(String id, String name, int scene) {
            this.id = id;
            this.name = name;
            this.scene = scene;
        }
    }

    public static class Preset {
        public String name;
        public final int scene;
        public final boolean[] partStates;

        public Preset(String name, int scene, boolean[] states) {
            this.name = name;
            this.scene = scene;
            this.partStates = new boolean[8];
            System.arraycopy(states, 0, partStates, 0, Math.min(8, states.length));
        }

        public Preset copy(String newName) {
            return new Preset(newName, this.scene, this.partStates.clone());
        }

        public String getActivePartsSummary() {
            StringBuilder summary = new StringBuilder("PARTS: ");
            boolean any = false;
            for (int i = 0; i < 8; i++) {
                if (partStates[i]) {
                    if (any) summary.append(", ");
                    summary.append(i + 1);
                    any = true;
                }
            }
            if (!any) summary.append("NONE");
            return summary.toString();
        }

        public String getShortActivePartsSummary() {
            return getActivePartsSummary();
        }
    }

    public static class Setlist {
        public final String name;
        public final List<String> bankIds = new ArrayList<>();
        public int currentMusicIndex = -1;

        public Setlist(String name) {
            this.name = name;
        }

        public void addBank(String bankId) {
            if (bankId != null && !bankId.isEmpty() && !bankIds.contains(bankId)) {
                bankIds.add(bankId);
            }
        }

        public void removeBank(String bankId) {
            bankIds.remove(bankId);
        }

        public void moveBankUp(String bankId) {
            int position = bankIds.indexOf(bankId);
            if (position > 0) Collections.swap(bankIds, position, position - 1);
        }

        public void moveBankDown(String bankId) {
            int position = bankIds.indexOf(bankId);
            if (position >= 0 && position < bankIds.size() - 1) {
                Collections.swap(bankIds, position, position + 1);
            }
        }
    }
}
