package gg.veyra.client.cosmetics.access;

public interface ModelPartScaleAccess {
    float veyra$scaleX();

    float veyra$scaleY();

    float veyra$scaleZ();

    void veyra$setScale(float x, float y, float z);

    /** Whether the part is only hidden because something else is drawn in its place, so what it carries still follows it. */
    void veyra$setReplaced(boolean replaced);
}
