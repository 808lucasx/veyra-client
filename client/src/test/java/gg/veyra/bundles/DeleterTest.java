package gg.veyra.bundles;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import gg.veyra.bundles.Deleter.Pending;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class DeleterTest {
    @TempDir
    Path game;
    private Path list;
    private Deleter.Layout layout;

    @BeforeEach
    void folders() throws IOException {
        Files.createDirectories(game.resolve("mods"));
        Files.createDirectories(game.resolve(".veyra-bundles/staging"));
        list = game.resolve(".veyra-bundles").resolve(Deleter.LIST);
        layout = new Deleter.Layout(game, game.resolve("mods"), list.getParent());
    }

    private String put(String name, String content) throws IOException {
        return Deleter.sha1(Files.writeString(game.resolve("mods").resolve(name), content));
    }

    private String stage(String content) throws IOException {
        Path staging = game.resolve(".veyra-bundles/staging");
        String sha1 = Deleter.sha1(Files.writeString(staging.resolve("new"), content));
        Files.move(staging.resolve("new"), staging.resolve(sha1));
        return sha1;
    }

    private Map<String, String> mods() throws IOException {
        Map<String, String> found = new TreeMap<>();
        try (var files = Files.list(game.resolve("mods"))) {
            for (Path file : files.toList()) found.put(file.getFileName().toString(), Files.readString(file));
        }
        return found;
    }

    @Test
    void queuedPathsCannotEscapeTheProfile() throws Exception {
        Path outside = Files.writeString(game.resolve("outside.jar"), "keep");
        Map<String, Pending> pending = new TreeMap<>();
        pending.put("mods/../outside.jar", new Pending(Deleter.sha1(outside), null));
        Deleter.finish(layout, pending, path -> false, 1, line -> { }, () -> { });
        assertEquals("keep", Files.readString(outside));
    }

    @Test
    void shutdownChangesOnlyTheSelectedProfile() throws Exception {
        put("a.jar", "default profile");
        Path mods = game.resolve("profiles/player one/mods");
        Path dir = mods.resolve(Deleter.DIR);
        Path staging = Files.createDirectories(dir.resolve(Deleter.STAGING));
        String old = Deleter.sha1(Files.writeString(mods.resolve("a.jar"), "old"));
        String next = stage("new");
        Files.copy(list.getParent().resolve(Deleter.STAGING).resolve(next), staging.resolve(next));
        Deleter.write(dir.resolve(Deleter.LIST), Map.of("mods/a.jar", new Pending(old, next)));
        Deleter.main(new String[]{String.valueOf(Long.MAX_VALUE), game.toString(), mods.toString(), dir.toString()});
        assertEquals("new", Files.readString(mods.resolve("a.jar")));
        assertEquals("default profile", Files.readString(game.resolve("mods/a.jar")));
    }

    @Test
    void finishesTheListOnceTheGameIsGone() throws Exception {
        Path child = Files.writeString(game.resolve("Game.java"),
            "class Game { public static void main(String[] args) throws Exception { Thread.sleep(1000); } }");
        Process running = new ProcessBuilder(ProcessHandle.current().info().command().orElseThrow(), child.toString()).start();
        Map<String, Pending> pending = new TreeMap<>();
        pending.put("mods/swapped out.jar", new Pending(put("swapped out.jar", "old"), null));
        pending.put("mods/swapped in.jar", new Pending(null, stage("new")));
        pending.put("mods/same.jar", new Pending(put("same.jar", "1"), stage("2")));
        pending.put("mods/done.jar", new Pending("gone", null));
        pending.put("mods/mine.jar", new Pending("before", stage("3")));
        put("mine.jar", "the user's");
        pending.put("mods/kept.jar", new Pending("before", null));
        put("kept.jar", "the user's too");
        Deleter.write(list, pending);
        assertEquals(pending, Deleter.read(list));

        Deleter.main(new String[]{String.valueOf(running.pid()), game.toString()});

        assertFalse(running.isAlive());
        assertEquals(Map.of("swapped in.jar", "new", "same.jar", "2", "mine.jar", "the user's", "kept.jar", "the user's too"), mods());
        assertEquals(Map.of(), Deleter.read(list));
    }

    @Test
    void aCopyThatFailsLeavesModsAsItWasUntilItWorks() throws Exception {
        Map<String, Pending> pending = new TreeMap<>();
        pending.put("mods/a.jar", new Pending(put("a.jar", "old"), null));
        pending.put("mods/b.jar", new Pending(null, stage("b")));
        String lost = stage("lost");
        Files.delete(game.resolve(".veyra-bundles/staging").resolve(lost));
        pending.put("mods/c.jar", new Pending(null, lost));
        pending.put("mods/d.jar", new Pending(put("d.jar", "d1"), stage("d2")));
        Deleter.write(list, pending);

        Deleter.main(new String[]{String.valueOf(Long.MAX_VALUE), game.toString()});
        assertEquals(Map.of("a.jar", "old", "d.jar", "d1"), mods());
        assertEquals(pending, Deleter.read(list));

        stage("lost");
        Deleter.main(new String[]{String.valueOf(Long.MAX_VALUE), game.toString()});
        assertEquals(Map.of("b.jar", "b", "c.jar", "lost", "d.jar", "d2"), mods());
        assertEquals(Map.of(), Deleter.read(list));
    }

    @Test
    void aStuckWriteInAnotherFolderHoldsNothingBack() throws Exception {
        Map<String, Pending> pending = new TreeMap<>();
        pending.put("mods/a.jar", new Pending(put("a.jar", "old"), null));
        pending.put("resourcepacks/p.zip", new Pending(null, "lost"));
        Deleter.finish(layout, pending, path -> false, 1, line -> { }, () -> { });
        assertEquals(Map.of(), mods());
        assertEquals(Set.of("resourcepacks/p.zip"), pending.keySet());
    }

    @Test
    void replacesNothingBeforeItsCopyIsWritten() throws Exception {
        String mine = put("a.jar", "the user's");
        Map<String, Pending> pending = new TreeMap<>();
        pending.put("mods/a.jar", new Pending(mine, stage("bundled")));
        pending.put("mods/a.jar.disabled", new Pending(null, mine));
        Deleter.finish(layout, pending, path -> false, 1, line -> { }, () -> { });
        assertEquals(Map.of("a.jar", "the user's"), mods());
        assertEquals(Set.of("mods/a.jar", "mods/a.jar.disabled"), pending.keySet());

        stage("the user's");
        Deleter.finish(layout, pending, path -> false, 1, line -> { }, () -> { });
        assertEquals(Map.of("a.jar", "bundled", "a.jar.disabled", "the user's"), mods());
        assertEquals(Map.of(), pending);
    }

    @Test
    void aJarStaysWhenTheUserTookTheNameItMovesTo() throws Exception {
        for (String replacement : new String[]{null, stage("bundled")}) {
            Map<String, Pending> pending = new TreeMap<>();
            String mine = put("a.jar", "the user's");
            put("a.jar.disabled", "another one");
            pending.put("mods/a.jar", new Pending(mine, replacement));
            pending.put("mods/a.jar.disabled", new Pending(null, mine));
            Deleter.finish(layout, pending, path -> false, 1, line -> { }, () -> { });
            assertEquals(Map.of("a.jar", "the user's", "a.jar.disabled", "another one"), mods());
            assertEquals(Map.of(), pending);
        }
    }

    @Test
    void stopsOnceTheNextLaunchTookTheListOver() throws Exception {
        Map<String, Pending> left = new TreeMap<>();
        left.put("mods/a.jar", new Pending(put("a.jar", "old"), null));
        Deleter.finish(layout, left, path -> !left.equals(Deleter.read(list)), 1, line -> { }, () -> Deleter.write(list, left));
        assertEquals(Map.of("a.jar", "old"), mods());
    }
}
