package gg.veyra.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.CrashReport;
import net.minecraft.client.Minecraft;
//? if > 1.8.9 {
import net.minecraft.client.Options;
import net.minecraft.client.resources.language.LanguageManager;
//?}
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import java.io.PrintWriter;
import java.io.StringWriter;

@Mixin(Minecraft.class)
public class MixinMinecraftSystemReport {
    @Unique
    private static final Logger VEYRA_LOGGER = LoggerFactory.getLogger("veyra/crash-details");

    //? if > 1.8.9 {
    @WrapMethod(
        method = "fillReport(Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/resources/language/LanguageManager;Ljava/lang/String;Lnet/minecraft/client/Options;Lnet/minecraft/CrashReport;)V"
    )
    private static void veyra$guardSystemDetails(
        Minecraft minecraft,
        LanguageManager languageManager,
        String launchedVersion,
        Options options,
        CrashReport report,
        Operation<Void> original
    ) {
        try {
            original.call(minecraft, languageManager, launchedVersion, options, report);
        } catch (Throwable t) {
            VEYRA_LOGGER.error("Failed to collect client system details for the crash report", t);
            report.addCategory("System Details Failure").setDetail("Error", veyra$stackTrace(t));
        }
    }
    //?} else {
    /*@WrapMethod(method = "populateCrashReport(Lnet/minecraft/util/crash/CrashReport;)Lnet/minecraft/util/crash/CrashReport;")
    private CrashReport veyra$guardSystemDetails(CrashReport report, Operation<CrashReport> original) {
        try {
            return original.call(report);
        } catch (Throwable t) {
            VEYRA_LOGGER.error("Failed to collect client system details for the crash report", t);
            report.addCategory("System Details Failure").add("Error", veyra$stackTrace(t));
            return report;
        }
    }
    *///?}

    @Unique
    private static String veyra$stackTrace(Throwable t) {
        StringWriter writer = new StringWriter();
        try (PrintWriter printer = new PrintWriter(writer)) {
            t.printStackTrace(printer);
        }
        return writer.toString().replace("\r\n", "\n").strip().replace("\n", "\n\t\t");
    }
}
