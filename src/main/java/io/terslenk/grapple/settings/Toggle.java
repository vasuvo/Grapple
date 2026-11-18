package io.terslenk.grapple.settings;

import io.terslenk.grapple.config.GrappleSettings;
import java.util.Arrays;
import java.util.Optional;

/**
 * Every on/off preference a player can set with {@code /grapple settings}.
 *
 * <h2>Adding a setting</h2>
 * <ol>
 *   <li>Add a constant here with a unique, lowercase {@code id} (it is the command argument and the
 *       storage key, so don't rename it later or players lose their choice).</li>
 *   <li>Add its server default to {@link GrappleSettings.PlayerDefaults}, {@code config.yml}
 *       ({@code player-defaults}) and the switch in {@link #serverDefault}.</li>
 *   <li>Read it where it matters with {@link PlayerSettings#get}.</li>
 * </ol>
 * The settings menu and command pick new constants up automatically.
 */
public enum Toggle {

    AUTO_RELEASE("auto-release", "Auto-release",
            "Let go automatically when you reach the hook. Turn off to stay hooked until you left-click.");

    private final String id;
    private final String displayName;
    private final String description;

    Toggle(String id, String displayName, String description) {
        this.id = id;
        this.displayName = displayName;
        this.description = description;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public String description() {
        return description;
    }

    /** Value used for players who haven't chosen, from {@code player-defaults} in config.yml. */
    public boolean serverDefault(GrappleSettings settings) {
        return switch (this) {
            case AUTO_RELEASE -> settings.playerDefaults().autoRelease();
        };
    }

    public static Optional<Toggle> byId(String id) {
        return Arrays.stream(values()).filter(t -> t.id.equalsIgnoreCase(id)).findFirst();
    }
}
