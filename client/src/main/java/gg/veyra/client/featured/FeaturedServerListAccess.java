package gg.veyra.client.featured;

//? if > 1.8.9 {
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.multiplayer.ServerData;

public interface FeaturedServerListAccess {
    void veyra$rebuildFeaturedServers();
    void veyra$saveFeaturedServer(FeaturedServerRowRegistry.Row row, int moveDirection);
    void veyra$moveSavedRow(ServerSelectionList.OnlineServerEntry moved, ServerData neighbor);
}
//?} else {
/*import java.util.List;

public interface FeaturedServerListAccess {
    void veyra$rebuildFeaturedServers();
    void veyra$saveFeaturedServer(FeaturedServerRowRegistry.Row row);
    List<String> veyra$folders();
}
*///?}
