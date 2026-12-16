#version 330 core
// One step of the far shadow map: for each column of the height map, the height below which the main light is blocked.
// Each step looks twice as far towards the light as the one before, so a dozen steps cross the whole map.
uniform sampler2D u_Source;
uniform ivec2 u_Offset;   // how far towards the light this step looks, in cells
uniform float u_Drop;     // how much the light's ray rises over that distance, in blocks
uniform ivec2 u_Origin;   // the map wraps around: the texel holding its lowest corner
uniform int u_First;      // the first step reads heights; later ones keep what they have found so far
out float shadowTop;

void main() {
    ivec2 size = textureSize(u_Source, 0);
    ivec2 here = ivec2(gl_FragCoord.xy);
    ivec2 local = (here - u_Origin + size) % size;
    ivec2 there = local + u_Offset;
    float found = u_First == 1 ? -10000.0 : texelFetch(u_Source, here, 0).r;
    if (all(greaterThanEqual(there, ivec2(0))) && all(lessThan(there, size))) {
        found = max(found, texelFetch(u_Source, (there + u_Origin) % size, 0).r - u_Drop);
    }
    shadowTop = found;
}
