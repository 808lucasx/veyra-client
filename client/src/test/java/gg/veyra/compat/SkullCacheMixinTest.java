package gg.veyra.compat;

import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import org.junit.jupiter.api.Test;
import org.polyfrost.skinlayers.SkullLayerBinder.Baked;
import org.polyfrost.skinlayers.SkullLayerBinder.trimReady$$inlined$sortedBy$1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class SkullCacheMixinTest {
    @Test
    void injectedComparatorFreezesBothReadsAndRefreshesForTheNextTrim() {
        assumeTrue(FabricLoader.getInstance().getModContainer("minecraft").orElseThrow()
                .getMetadata().getVersion().getFriendlyString().equals("1.8.9"));
        var first = Map.entry(1, new Baked(10));
        var second = Map.entry(2, new Baked(20));
        var comparator = new trimReady$$inlined$sortedBy$1();
        assertEquals(-1, comparator.compare(first, second));
        first.getValue().setUsed(30);
        assertEquals(-1, comparator.compare(first, second), "Mixin must freeze the first getUsed call");
        second.getValue().setUsed(0);
        assertEquals(1, comparator.compare(second, first), "Mixin must freeze the second getUsed call");
        assertEquals(1, new trimReady$$inlined$sortedBy$1().compare(first, second), "A fresh trim must read fresh keys");
    }
}
