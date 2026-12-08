package gg.veyra.client.gui.pausescreen;

public interface ClientTranslationsAccess {
    // what a key translates to without server or world resource packs, or null if only those packs translate it
    String veyra$clientTranslation(String key);
}
