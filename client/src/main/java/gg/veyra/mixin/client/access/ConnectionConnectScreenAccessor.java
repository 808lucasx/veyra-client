package gg.veyra.mixin.client.access;

//? if > 1.8.9 {
import io.netty.channel.ChannelFuture;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ConnectScreen.class)
public interface ConnectionConnectScreenAccessor {
    @Accessor("parent")
    Screen veyraParent();

    @Accessor("status")
    Component veyraStatus();

    @Accessor("connection")
    Connection veyraConnection();

    @Accessor("channelFuture")
    ChannelFuture veyraChannelFuture();

    @Accessor("channelFuture")
    void veyraSetChannelFuture(ChannelFuture future);

    @Accessor("aborted")
    void veyraSetAborted(boolean aborted);
}
//?}
