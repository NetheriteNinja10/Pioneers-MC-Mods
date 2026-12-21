// Light in texture pixels on entities, held and dropped items and the game's own terrain: each texel of the model's
// texture takes one value, so the steps stay on the model as it moves. Added to the game's fragment shaders, which
// declare Sampler0 and texCoord0 before this.
uniform int pr_lightPixels;   // texels per block, 16 = one per pixel of an ordinary texture; 0 leaves light smooth

vec4 pr_stepped(vec4 value) {
    if (pr_lightPixels <= 0) return value;
    float cell = 16.0 / float(pr_lightPixels);   // texture pixels to a step
    vec2 at = texCoord0 * vec2(textureSize(Sampler0, 0)) / cell;
    vec2 dx = dFdx(at), dy = dFdy(at);
    float det = dx.x * dy.y - dy.x * dx.y;
    if (abs(det) < 1e-9) return value;
    // how far, in screen pixels, the middle of this texel is from here
    vec2 to = floor(at) + 0.5 - at;
    vec2 screen = vec2(to.x * dy.y - dy.x * to.y, dx.x * to.y - to.x * dx.y) / det;
    return clamp(value + dFdx(value) * screen.x + dFdy(value) * screen.y, 0.0, 1.0);
}
