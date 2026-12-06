package controllers;

import java.time.Duration;
import java.util.LinkedHashMap;

/** Shares finished map images across the full map and individual route previews. */
final class MapTileCache {
    private static final int MAX_CHARACTERS = 6 * 1024 * 1024;
    private static final long MAX_AGE = Duration.ofMinutes(10).toNanos();

    private final LinkedHashMap<String, Tile> tiles = new LinkedHashMap<>(64, 0.75f, true);
    private int characters;

    synchronized String get(String url) {
        Tile tile = tiles.get(url);
        if (tile == null) return null;
        if (System.nanoTime() - tile.created() < MAX_AGE) return tile.image();
        tiles.remove(url);
        characters -= tile.image().length();
        return null;
    }

    synchronized void put(String url, String image) {
        if (url == null || !url.startsWith("https://tile.openstreetmap.org/") || image == null
                || !image.startsWith("data:image/png;base64,") || image.length() > MAX_CHARACTERS) return;

        Tile replaced = tiles.put(url, new Tile(image, System.nanoTime()));
        if (replaced != null) characters -= replaced.image().length();
        characters += image.length();
        while (characters > MAX_CHARACTERS) {
            characters -= tiles.pollFirstEntry().getValue().image().length();
        }
    }

    private record Tile(String image, long created) { }
}
