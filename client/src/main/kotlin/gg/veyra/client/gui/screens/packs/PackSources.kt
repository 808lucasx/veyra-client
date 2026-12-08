package gg.veyra.client.gui.screens.packs

import java.nio.file.Path
//? if > 1.8.9 {
import net.minecraft.server.packs.FilePackResources
import net.minecraft.server.packs.PathPackResources
import net.minecraft.server.packs.repository.Pack
import gg.veyra.mixin.client.access.PackFileSupplierAccessor
import gg.veyra.mixin.client.access.PackPathSupplierAccessor
import gg.veyra.mixin.client.access.PackResourcesAccessor

internal object PackSources {
    fun pathOf(pack: Pack): Path? = runCatching {
        when (val supplier = (pack as Any as PackResourcesAccessor).`veyra$resources`()) {
            is PathPackResources.PathResourcesSupplier -> (supplier as Any as PackPathSupplierAccessor).`veyra$content`()
            is FilePackResources.FileResourcesSupplier -> (supplier as Any as PackFileSupplierAccessor).`veyra$content`()?.toPath()
            else -> null
        }
    }.getOrNull()
}
//?}
