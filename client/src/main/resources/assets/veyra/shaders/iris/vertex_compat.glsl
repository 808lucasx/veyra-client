vec4 veyra_vertex() {
    vec4 veyra_position = gl_Vertex;
    veyra_position.y += veyra_lift(veyra_position.xyz);
    return veyra_position;
}
