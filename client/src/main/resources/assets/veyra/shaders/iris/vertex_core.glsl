vec3 veyra_vaPosition() {
    vec3 veyra_position = vaPosition + chunkOffset;
    veyra_position.y += veyra_lift(veyra_position);
    return veyra_position - chunkOffset;
}
