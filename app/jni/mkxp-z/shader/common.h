#ifdef GLSLES

#ifdef FRAGMENT_SHADER
/* Only the fragment shader has no default float precision.
 * mediump (fp16 on Adreno/Mali) cannot address texels of big textures
 * (tilesets are often 2000-5000 px tall): tiles sample the wrong place,
 * shimmer while scrolling or vanish. Use highp whenever the GPU has it. */
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
#endif

#else

/* Desktop GLSL doesn't know about these */
#define highp
#define mediump
#define lowp

#endif
