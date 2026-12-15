package org.Cry_Legende.sHRelay.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RelaySettingsTest {

    private static final String CONSOLE = RelayProtocol.MODE_CONSOLE;
    private static final String PLAYER = RelayProtocol.MODE_PLAYER;
    private static final Map<String, Object> JAR = Map.of("allowed-commands", List.of(),
        "allowed-console-commands", List.of("*"));

    @Test
    void sansListeToutPasseCommeAvant() {
        RelaySettings s = RelaySettings.of(Map.of(), JAR);
        assertTrue(s.allows(CONSOLE, "lpv user x parent set fondateur"));
        assertTrue(s.allows(PLAYER, "glist"));
    }

    @Test
    void cleAbsenteDuJarSuitLaListeBlanche() {
        RelaySettings s = RelaySettings.of(Map.of("allowed-commands", List.of("ban")), Map.of());
        assertTrue(s.allows(CONSOLE, "ban X 1d"));
        assertFalse(s.allows(CONSOLE, "shutdown"));
    }

    @Test
    void consoleFermeeJoueurListe() {
        RelaySettings s = RelaySettings.of(Map.of(
            "allowed-commands", List.of("mute", "ban", "kick"),
            "allowed-console-commands", List.of()), JAR);
        assertTrue(s.allows(PLAYER, "mute Pseudo 1h insulte -s"));
        assertTrue(s.allows(PLAYER, "/BAN Pseudo"));
        assertFalse(s.allows(PLAYER, "lpv user Pseudo parent set fondateur"));
        assertFalse(s.allows(CONSOLE, "ban Pseudo"));
        assertFalse(s.allows(CONSOLE, "kick Pseudo"));
        assertFalse(s.allows(CONSOLE, "end"));
    }

    @Test
    void consoleAvecSaPropreListe() {
        RelaySettings s = RelaySettings.of(Map.of(
            "allowed-commands", List.of("mute"),
            "allowed-console-commands", List.of("/premium", "cracked")), JAR);
        assertTrue(s.allows(CONSOLE, "premium Pseudo"));
        assertTrue(s.allows(CONSOLE, "  cracked Pseudo"));
        assertFalse(s.allows(CONSOLE, "mute Pseudo"));
        assertTrue(s.allows(PLAYER, "mute Pseudo"));
        assertFalse(s.allows(PLAYER, "premium Pseudo"));
    }

    @Test
    void racineSansSlashNiCasse() {
        assertTrue(RelaySettings.root("//Ban  X").equals("ban"));
        assertTrue(RelaySettings.root("litebans:ban X").equals("litebans:ban"));
    }
}
