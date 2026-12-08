package gg.veyra.mixin.client.access;

//? if > 1.8.9 {
import com.mojang.blaze3d.audio.Channel;
import java.util.concurrent.atomic.AtomicBoolean;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Channel.class)
public interface ChannelAccessor {
    @Accessor("source")
    int veyra$source();

    @Accessor("initialized")
    AtomicBoolean veyra$initialized();
}
//?}
