#version 120

varying vec4 vertexColor;
varying vec2 lightCoord;
varying vec2 texCoord0;
varying vec3 viewPosition;
varying vec3 viewNormal;

void main() {
    vec4 eye = gl_ModelViewMatrix * gl_Vertex;
    gl_Position = gl_ProjectionMatrix * eye;
    viewPosition = eye.xyz;
    viewNormal = normalize(gl_NormalMatrix * gl_Normal);
    vec3 light = gl_LightModel.ambient.rgb;
    for (int i = 0; i < 2; i++) {
        light += gl_LightSource[i].ambient.rgb + gl_LightSource[i].diffuse.rgb * max(dot(viewNormal, normalize(gl_LightSource[i].position.xyz)), 0.0);
    }
    vertexColor = vec4(min(gl_Color.rgb * light, vec3(1.0)), gl_Color.a);
    lightCoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    // the texture holds 22x17 of the 64x32 layout the cape model is mapped to
    texCoord0 = gl_MultiTexCoord0.xy * vec2(64.0 / 22.0, 32.0 / 17.0);
}
