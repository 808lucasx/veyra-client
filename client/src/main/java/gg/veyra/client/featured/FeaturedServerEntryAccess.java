package gg.veyra.client.featured;

public interface FeaturedServerEntryAccess {
    FeaturedServerRowRegistry.Row veyra$featuredRow();
    void veyra$setFeaturedRow(FeaturedServerRowRegistry.Row row);
}
