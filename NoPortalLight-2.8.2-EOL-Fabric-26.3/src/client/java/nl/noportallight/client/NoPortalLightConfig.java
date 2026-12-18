package nl.noportallight.client;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Client-side visual settings for NoPortalLight. */
public final class NoPortalLightConfig {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("no-portal-light.properties");
    private static volatile int activeColor = 0xFF0000;
    // Kept for backwards compatibility with existing config files. EOL OFF
    // deliberately uses the original vanilla portal texture without tinting.
    private static volatile int inactiveColor = 0x800080;
    // When enabled, EOL-ON also displays the untouched vanilla portal texture.
    private static volatile boolean activeColorUsesVanilla;

    private NoPortalLightConfig() {}

    public static int activeColor() { return activeColor; }
    public static int inactiveColor() { return inactiveColor; }
    public static boolean activeColorUsesVanilla() { return activeColorUsesVanilla; }

    public static String activeColorHex() {
        return String.format("#%06X", activeColor & 0xFFFFFF);
    }

    public static void setActiveColor(int red, int green, int blue) {
        setActiveColor(rgb(red, green, blue));
    }

    public static void setActiveColor(int color) {
        activeColor = color & 0xFFFFFF;
        activeColorUsesVanilla = false;
        NoPortalLightClient.requestWorldRefresh();
    }

    /** Switches EOL-ON to the untouched vanilla Nether portal texture. */
    public static void useVanillaActiveColor() {
        activeColor = 0xFFFFFF;
        activeColorUsesVanilla = true;
        NoPortalLightClient.requestWorldRefresh();
    }

    public static void setInactiveColor(int red, int green, int blue) {
        inactiveColor = rgb(red, green, blue);
        NoPortalLightClient.requestWorldRefresh();
    }

    /** Returns the parsed RGB value, or null until exactly six hex digits exist. */
    public static Integer parseHexColor(String value) {
        if (value == null) return null;
        String hex = value.trim();
        if (hex.startsWith("#")) hex = hex.substring(1);
        if (hex.length() != 6 || !hex.matches("[0-9a-fA-F]{6}")) return null;
        try {
            return Integer.parseInt(hex, 16) & 0xFFFFFF;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public static int channel(int color, int channel) {
        return switch (channel) {
            case 0 -> (color >> 16) & 0xFF;
            case 1 -> (color >> 8) & 0xFF;
            default -> color & 0xFF;
        };
    }

    private static int rgb(int red, int green, int blue) {
        return (clamp(red) << 16) | (clamp(green) << 8) | clamp(blue);
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(255, value));
    }

    public static void load() {
        if (!Files.exists(FILE)) return;
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(FILE)) {
            properties.load(input);
            activeColor = parse(properties.getProperty("active-color"), 0xFF0000);
            inactiveColor = parse(properties.getProperty("inactive-color"), 0x800080);
            activeColorUsesVanilla = Boolean.parseBoolean(properties.getProperty("active-color-vanilla", "false"));
            if (activeColorUsesVanilla) activeColor = 0xFFFFFF;
        } catch (IOException | IllegalArgumentException exception) {
            System.err.println("[NoPortalLight] Could not read config: " + exception.getMessage());
        }
    }

    public static void save() {
        Properties properties = new Properties();
        properties.setProperty("active-color", String.format("#%06X", activeColor & 0xFFFFFF));
        properties.setProperty("inactive-color", String.format("#%06X", inactiveColor & 0xFFFFFF));
        properties.setProperty("active-color-vanilla", Boolean.toString(activeColorUsesVanilla));
        try {
            Files.createDirectories(FILE.getParent());
            try (OutputStream output = Files.newOutputStream(FILE)) {
                properties.store(output, "NoPortalLight client visual settings");
            }
        } catch (IOException exception) {
            System.err.println("[NoPortalLight] Could not save config: " + exception.getMessage());
        }
    }

    private static int parse(String value, int fallback) {
        Integer parsed = parseHexColor(value);
        return parsed == null ? fallback : parsed;
    }
}
