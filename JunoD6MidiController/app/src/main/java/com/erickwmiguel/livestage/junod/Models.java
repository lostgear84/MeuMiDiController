package com.erickwmiguel.livestage.junod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Models {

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
