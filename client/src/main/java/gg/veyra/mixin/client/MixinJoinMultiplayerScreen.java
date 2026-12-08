package gg.veyra.mixin.client;

//? if > 1.8.9 {
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.network.chat.Component;
import gg.veyra.client.featured.FeaturedServerListAccess;
import gg.veyra.client.featured.FeaturedServerModelsKt;
import gg.veyra.client.featured.FeaturedServerRowRegistry;
import gg.veyra.client.featured.FeaturedServers;
import gg.veyra.client.featured.ServerFolders;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.ArrayList;
import java.util.Comparator;

@Mixin(JoinMultiplayerScreen.class)
public abstract class MixinJoinMultiplayerScreen extends Screen {
    @Unique private static final int BUTTON_ROW_WIDTH = 308;
    @Unique private static final int BUTTON_GAP = 4;
    @Unique private static final int VANILLA_BUTTON_WIDTH = 74;
    @Unique private static final int LABEL_PADDING = 8;
    @Unique private static final int SCREEN_MARGIN = 10;

    @Shadow protected ServerSelectionList serverSelectionList;
    @Shadow private Button editButton;
    //? if >= 26.3 {
    @Shadow private Button joinButton;
    //?} else {
    /*@Shadow private Button selectButton;
    *///?}
    @Shadow private Button deleteButton;

    private long veyra$featuredRevision = Long.MIN_VALUE;
    @Unique private int veyra$foldersRevision = Integer.MIN_VALUE;
    @Unique private Button veyra$sortButton;

    protected MixinJoinMultiplayerScreen(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("RETURN"))
    private void veyra$initializeFeaturedServers(CallbackInfo ci) {
        FeaturedServers.warmUp();
        veyra$refreshFeaturedServers();

        veyra$sortButton = addRenderableWidget(Button.builder(Component.empty(), button -> {
            ServerFolders.cycleSort();
            veyra$labelSortButton();
            veyra$fitSortButton();
            veyra$refreshFeaturedServers();
        }).build());
        veyra$labelSortButton();
        veyra$fitSortButton();
    }

    //? if >= 1.21.10 {
    @Inject(method = "repositionElements", at = @At("RETURN"))
    private void veyra$refitSortButton(CallbackInfo ci) {
        veyra$fitSortButton();
    }
    //?}

    @Inject(method = "tick", at = @At("RETURN"))
    private void veyra$refreshFeaturedServersWhenChanged(CallbackInfo ci) {
        if (FeaturedServers.revision() != veyra$featuredRevision || ServerFolders.revision() != veyra$foldersRevision) {
            veyra$refreshFeaturedServers();
            if (veyra$sortButton != null) {
                veyra$labelSortButton();
                veyra$fitSortButton();
            }
        }
    }

    @Inject(method = "deleteCallback", at = @At("HEAD"))
    private void veyra$demoteDeletedFeaturedServer(boolean result, CallbackInfo ci) {
        if (!result || serverSelectionList == null) return;
        if (serverSelectionList.getSelected() instanceof ServerSelectionList.OnlineServerEntry entry) {
            FeaturedServers.dismissMultiplayerByAddress(entry.getServerData().ip);
            if (FeaturedServerRowRegistry.get(entry) == null) veyra$forgetFolder(entry);
        }
    }

    @Unique
    private void veyra$forgetFolder(ServerSelectionList.OnlineServerEntry entry) {
        var data = entry.getServerData();
        var address = FeaturedServerModelsKt.normalizeServerAddress(data.ip);
        var servers = ((JoinMultiplayerScreen) (Object) this).getServers();
        for (int index = 0; index < servers.size(); index++) {
            var other = servers.get(index);
            if (other != data && FeaturedServerModelsKt.normalizeServerAddress(other.ip).equals(address)) return;
        }
        ServerFolders.forget(data.ip);
    }

    @Unique
    private void veyra$fitSortButton() {
        if (veyra$sortButton == null || editButton == null) return;
        var row = new ArrayList<AbstractWidget>();
        for (var child : children()) {
            if (child instanceof Button button && button != veyra$sortButton && button.getY() == editButton.getY()) row.add(button);
        }
        if (row.isEmpty()) return;
        row.sort(Comparator.comparingInt(AbstractWidget::getX));
        row.add(row.size() - 1, veyra$sortButton);

        int labelWidth = 0;
        for (var button : row) labelWidth = Math.max(labelWidth, this.font.width(button.getMessage()) + LABEL_PADDING);
        int gaps = BUTTON_GAP * (row.size() - 1);
        int width = Math.max((BUTTON_ROW_WIDTH - gaps) / row.size(), Math.min(labelWidth, VANILLA_BUTTON_WIDTH));
        width = Math.min(width, (this.width - 2 * SCREEN_MARGIN - gaps) / row.size());
        int x = this.width / 2 - (width * row.size() + gaps) / 2;
        for (var button : row) {
            button.setWidth(width);
            button.setPosition(x, editButton.getY());
            x += width + BUTTON_GAP;
        }
    }

    @Unique
    private void veyra$labelSortButton() {
        var mode = switch (ServerFolders.sort()) {
            case CUSTOM -> Component.translatable("veyra.serverSort.custom");
            case A_Z -> Component.literal("A-Z");
            case Z_A -> Component.literal("Z-A");
        };
        veyra$sortButton.setMessage(Component.literal("\u21C5 ").append(mode));
        veyra$sortButton.setTooltip(Tooltip.create(Component.translatable("veyra.serverSort", mode)));
    }

    @Inject(method = "onSelectedChange", at = @At("RETURN"))
    private void veyra$disableRemoteRowEditing(CallbackInfo ci) {
        if (serverSelectionList == null) return;
        var row = FeaturedServerRowRegistry.get(serverSelectionList.getSelected());
        if (row == null) return;
        if (editButton != null) editButton.active = false;
        if (deleteButton != null) deleteButton.active = !row.header();
        //? if >= 26.3 {
        if (joinButton != null) joinButton.active = !row.header();
        //?} else {
        /*if (selectButton != null) selectButton.active = !row.header();
        *///?}
    }

    private void veyra$refreshFeaturedServers() {
        veyra$featuredRevision = FeaturedServers.revision();
        veyra$foldersRevision = ServerFolders.revision();
        if (serverSelectionList instanceof FeaturedServerListAccess access) {
            access.veyra$rebuildFeaturedServers();
        }
    }
}
//?} else {
/*import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.menu.multiplayer.MultiplayerServerListWidget;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.EntryListWidget;
import net.minecraft.client.gui.widget.ServerListEntryWidget;
import net.minecraft.client.options.ServerList;
import net.minecraft.client.options.ServerListEntry;
import net.minecraft.client.resource.language.I18n;
import gg.veyra.client.featured.FeaturedServerListAccess;
import gg.veyra.client.featured.FeaturedServerModelsKt;
import gg.veyra.client.featured.FeaturedServerRowRegistry;
import gg.veyra.client.featured.FeaturedServers;
import gg.veyra.client.featured.ServerFolders;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.lwjgl.input.Keyboard;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@Mixin(MultiplayerScreen.class)
public abstract class MixinJoinMultiplayerScreen extends Screen {
    @Unique private static final int SORT_BUTTON_ID = 0x50505301;
    @Unique private static final int BUTTON_ROW_WIDTH = 308;
    @Unique private static final int BUTTON_GAP = 4;
    @Unique private static final int VANILLA_BUTTON_WIDTH = 74;
    @Unique private static final int LABEL_PADDING = 8;
    @Unique private static final int SCREEN_MARGIN = 10;

    @Shadow private MultiplayerServerListWidget serverList;
    @Shadow private ServerList servers;
    @Shadow private ButtonWidget editButton;
    @Shadow private ButtonWidget joinButton;
    @Shadow private ButtonWidget deleteButton;
    @Shadow private boolean deleteServerConfirmationDialogOpen;

    @Shadow public abstract void moveToServer(int index);

    @Unique
    private long veyra$featuredRevision = Long.MIN_VALUE;

    @Unique
    private int veyra$foldersRevision = Integer.MIN_VALUE;

    @Unique
    private ButtonWidget veyra$sortButton;

    @Inject(method = "init", at = @At("RETURN"))
    private void veyra$initializeFeaturedServers(CallbackInfo ci) {
        FeaturedServers.warmUp();
        veyra$refreshFeaturedServers();
    }

    @Inject(method = "addButtons", at = @At("RETURN"))
    private void veyra$addSortButton(CallbackInfo ci) {
        if (editButton == null) return;
        veyra$sortButton = new ButtonWidget(SORT_BUTTON_ID, 0, editButton.y, VANILLA_BUTTON_WIDTH, 20, "");
        buttons.add(veyra$sortButton);
        veyra$labelSortButton();
        veyra$fitSortButton();
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void veyra$refreshFeaturedServersWhenChanged(CallbackInfo ci) {
        if (FeaturedServers.revision() != veyra$featuredRevision || ServerFolders.revision() != veyra$foldersRevision) {
            veyra$refreshFeaturedServers();
            if (veyra$sortButton != null) {
                veyra$labelSortButton();
                veyra$fitSortButton();
            }
        }
    }

    @Inject(method = "buttonClicked", at = @At("HEAD"), cancellable = true)
    private void veyra$cycleSort(ButtonWidget button, CallbackInfo ci) {
        if (button == null || button != veyra$sortButton) return;
        ci.cancel();
        if (!button.active) return;
        ServerFolders.cycleSort();
        veyra$labelSortButton();
        veyra$fitSortButton();
        veyra$refreshFeaturedServers();
    }

    @Unique
    private void veyra$labelSortButton() {
        String mode = switch (ServerFolders.sort()) {
            case CUSTOM -> I18n.translate("veyra.serverSort.custom");
            case A_Z -> "A-Z";
            case Z_A -> "Z-A";
        };
        veyra$sortButton.message = I18n.translate("veyra.serverSort", mode);
    }

    @Unique
    private void veyra$fitSortButton() {
        if (veyra$sortButton == null || editButton == null) return;
        var row = new ArrayList<ButtonWidget>();
        for (var button : buttons) {
            if (button != veyra$sortButton && button.y == editButton.y) row.add(button);
        }
        if (row.isEmpty()) return;
        row.sort(Comparator.comparingInt(button -> button.x));
        row.add(row.size() - 1, veyra$sortButton);

        int labelWidth = 0;
        for (var button : row) labelWidth = Math.max(labelWidth, textRenderer.getWidth(button.message) + LABEL_PADDING);
        int gaps = BUTTON_GAP * (row.size() - 1);
        int width = Math.max((BUTTON_ROW_WIDTH - gaps) / row.size(), Math.min(labelWidth, VANILLA_BUTTON_WIDTH));
        width = Math.min(width, (this.width - 2 * SCREEN_MARGIN - gaps) / row.size());
        int x = this.width / 2 - (width * row.size() + gaps) / 2;
        for (var button : row) {
            button.setWidth(width);
            button.x = x;
            button.y = editButton.y;
            x += width + BUTTON_GAP;
        }
    }

    @Inject(method = "confirmResult", at = @At("HEAD"))
    private void veyra$demoteDeletedFeaturedServer(boolean result, int id, CallbackInfo ci) {
        if (!deleteServerConfirmationDialogOpen || !result) return;
        if (veyra$selected() instanceof ServerListEntryWidget entry) {
            FeaturedServers.dismissMultiplayerByAddress(entry.fetchServer().ip);
            if (FeaturedServerRowRegistry.get(entry) == null) veyra$forgetFolder(entry.fetchServer());
        }
    }

    @WrapOperation(
        method = "confirmResult",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/options/ServerList;remove(I)V")
    )
    private void veyra$removeShownServer(ServerList list, int index, Operation<Void> original) {
        if (!(veyra$selected() instanceof ServerListEntryWidget entry)) return;
        int stored = veyra$storedIndex(entry.fetchServer());
        if (stored >= 0) original.call(list, stored);
    }

    @Unique
    private void veyra$forgetFolder(ServerListEntry data) {
        var address = FeaturedServerModelsKt.normalizeServerAddress(data.ip);
        for (int index = 0; index < servers.size(); index++) {
            var other = servers.get(index);
            if (other != data && FeaturedServerModelsKt.normalizeServerAddress(other.ip).equals(address)) return;
        }
        ServerFolders.forget(data.ip);
    }

    @Inject(method = "moveToServer", at = @At("RETURN"))
    private void veyra$disableRemoteRowEditing(int index, CallbackInfo ci) {
        var selected = veyra$selected();
        if (selected instanceof FeaturedServerRowRegistry.Header || selected instanceof FeaturedServerRowRegistry.FolderHeader) {
            joinButton.active = false;
            return;
        }
        if (FeaturedServerRowRegistry.get(selected) == null) return;
        editButton.active = false;
        deleteButton.active = false;
    }

    @Inject(method = "canMoveUp", at = @At("HEAD"), cancellable = true)
    private void veyra$canMoveUpInFolder(ServerListEntryWidget entry, int index, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(veyra$canMove(entry, -1));
    }

    @Inject(method = "canMoveDown", at = @At("HEAD"), cancellable = true)
    private void veyra$canMoveDownInFolder(ServerListEntryWidget entry, int index, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(veyra$canMove(entry, 1));
    }

    @Inject(method = "moveUp", at = @At("HEAD"), cancellable = true)
    private void veyra$moveUpInFolder(ServerListEntryWidget entry, int index, boolean moveToTop, CallbackInfo ci) {
        ci.cancel();
        veyra$move(entry, -1, moveToTop);
    }

    @Inject(method = "moveDown", at = @At("HEAD"), cancellable = true)
    private void veyra$moveDownInFolder(ServerListEntryWidget entry, int index, boolean moveToBottom, CallbackInfo ci) {
        ci.cancel();
        veyra$move(entry, 1, moveToBottom);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void veyra$moveWithKeys(char chr, int key, CallbackInfo ci) {
        if ((key != Keyboard.KEY_UP && key != Keyboard.KEY_DOWN) || !Screen.isShiftDown()) return;
        if (serverList == null || serverList.getCurrentServerIndex() < 0) return;
        ci.cancel();
        if (!(veyra$selected() instanceof ServerListEntryWidget entry)) return;
        int direction = key == Keyboard.KEY_UP ? -1 : 1;
        if (!veyra$canMove(entry, direction)) return;
        veyra$move(entry, direction, false);
        serverList.scroll(direction * serverList.getEntryHeight());
    }

    @Unique
    private boolean veyra$canMove(ServerListEntryWidget entry, int direction) {
        if (FeaturedServerRowRegistry.get(entry) != null || ServerFolders.sort() != ServerFolders.Sort.CUSTOM) return false;
        var group = veyra$folderGroup(entry.fetchServer());
        int position = veyra$position(group, entry.fetchServer());
        int target = position + direction;
        return position >= 0 && target >= 0 && target < group.size();
    }

    @Unique
    private void veyra$move(ServerListEntryWidget entry, int direction, boolean toEnd) {
        if (!veyra$canMove(entry, direction)) return;
        var data = entry.fetchServer();
        var group = veyra$folderGroup(data);
        int position = veyra$position(group, data);
        int target = toEnd ? (direction < 0 ? 0 : group.size() - 1) : position + direction;
        servers.swap(group.get(position), group.get(target));
        serverList.setServers(servers);
        moveToServer(serverList.getCurrentServerIndex());
    }

    @Unique
    private List<Integer> veyra$folderGroup(ServerListEntry data) {
        var folder = ServerFolders.folderOf(data.ip);
        var group = new ArrayList<Integer>();
        for (int index = 0; index < servers.size(); index++) {
            if (Objects.equals(ServerFolders.folderOf(servers.get(index).ip), folder)) group.add(index);
        }
        return group;
    }

    @Unique
    private int veyra$position(List<Integer> group, ServerListEntry data) {
        for (int position = 0; position < group.size(); position++) {
            if (servers.get(group.get(position)) == data) return position;
        }
        return -1;
    }

    @Unique
    private int veyra$storedIndex(ServerListEntry data) {
        for (int index = 0; index < servers.size(); index++) {
            if (servers.get(index) == data) return index;
        }
        return -1;
    }

    @Unique
    private EntryListWidget.Entry veyra$selected() {
        if (serverList == null) return null;
        int index = serverList.getCurrentServerIndex();
        return index < 0 ? null : serverList.getEntry(index);
    }

    @Unique
    private void veyra$refreshFeaturedServers() {
        veyra$featuredRevision = FeaturedServers.revision();
        veyra$foldersRevision = ServerFolders.revision();
        if (serverList instanceof FeaturedServerListAccess access) access.veyra$rebuildFeaturedServers();
        if (serverList != null && joinButton != null) moveToServer(serverList.getCurrentServerIndex());
    }
}
*///?}
