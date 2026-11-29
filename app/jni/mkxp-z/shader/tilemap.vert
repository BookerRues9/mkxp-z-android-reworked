uniform mat4 projMat;

uniform vec2 texSizeInv;
uniform vec2 translation;

uniform highp int aniIndex;

attribute vec2 position;
attribute vec2 texCoord;

varying vec2 v_texCoord;

const int nAutotiles = 7;
const float tileW = 32.0;
const float tileH = 32.0;
const float autotileW = 3.0*tileW;
const float autotileH = 4.0*tileW;
const float atAreaW = autotileW;
const float atAreaH = autotileH*float(nAutotiles);
const float atAniOffsetX = 3.0*tileW;
const float atAniOffsetY = tileH;

uniform int atFrames[nAutotiles];

void main()
{
    vec2 tex = texCoord;

    /* Only autotile texcoords (left column of the atlas) are animated.
     * Clamp the array index: regular tileset tiles have tex.y far beyond
     * the autotile area, and out-of-bounds uniform array reads (plus the
     * resulting division by zero) are undefined. Adreno drops those
     * vertices, making whole rows of tiles vanish or flicker. */
    int pred = int(tex.x <= atAreaW && tex.y <= atAreaH);
    int atIndex = int(clamp(tex.y / autotileH, 0.0, float(nAutotiles - 1)));
    int nFrames = atFrames[atIndex];
    if (nFrames < 1) nFrames = 1;
    int frame = aniIndex - nFrames * (aniIndex / nFrames);
    int row = frame / 8;
    int col = frame - 8 * row;
    tex.x += atAniOffsetX * float(col * pred);
    tex.y += atAniOffsetY * float(row * pred);

    gl_Position = projMat * vec4(position + translation, 0, 1);

    v_texCoord = tex * texSizeInv;
}
