package gg.veyra.bundles;

import gg.veyra.bundles.Deleter.Pending;
import gg.veyra.bundles.Planner.Tracked;
import gg.veyra.bundles.api.BundleService.Choice;
import gg.veyra.bundles.api.BundleService.UpdateMode;
import gg.veyra.bundles.api.BundleService.UserUpdate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentNavigableMap;
import java.util.concurrent.ConcurrentSkipListMap;

final class State {
    Map<String, Tracked> files = new TreeMap<>();
    Set<String> removed = new TreeSet<>();
    Map<String, Map<String, Choice>> choices = new TreeMap<>();
    Set<String> answeredBundles = new TreeSet<>();
    Set<String> answeredOptional = new TreeSet<>();
    Map<String, Map<String, String>> overrides = new TreeMap<>();
    Map<String, String> merged = new TreeMap<>();
    ConcurrentNavigableMap<String, Pending> pending = new ConcurrentSkipListMap<>();
    List<Deferred> deferred;
    Map<String, Set<String>> typeOptOuts = new TreeMap<>();
    boolean onboarded;
    Map<String, String> declinedUpdates = new TreeMap<>();
    List<UserUpdate> userUpdates = new ArrayList<>();
    long lastCheck;
    String catalog;

    void fill() {
        if (files == null) files = new TreeMap<>();
        if (removed == null) removed = new TreeSet<>();
        if (choices == null) choices = new TreeMap<>();
        if (answeredBundles == null) answeredBundles = new TreeSet<>();
        if (answeredOptional == null) answeredOptional = new TreeSet<>();
        if (overrides == null) overrides = new TreeMap<>();
        if (merged == null) merged = new TreeMap<>();
        if (pending == null) pending = new ConcurrentSkipListMap<>();
        if (declinedUpdates == null) declinedUpdates = new TreeMap<>();
        if (typeOptOuts == null) typeOptOuts = new TreeMap<>();
        if (userUpdates == null) userUpdates = new ArrayList<>();
    }

    static final class Config {
        boolean enabled = true;
        String metaUrl = "https://89.144.42.173/veyra/dist";
        String channel = "stable";
        Map<String, Boolean> bundles = new TreeMap<>();
        UpdateMode updateMode = UpdateMode.PROMPT;
    }

    record Deferred(String delete, String stagedFrom, String moveTo, String sha1) {
    }
}
