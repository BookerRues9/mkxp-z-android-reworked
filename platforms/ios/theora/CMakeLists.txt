# libtheora (decoder) as a static library, for the iOS build.
# The Android build compiles the same files (app/jni/libtheora.mk).
cmake_minimum_required(VERSION 3.16)
project(theora C)
set(T "${THEORA_SRC}")
add_library(theoradec STATIC
  ${T}/lib/apiwrapper.c ${T}/lib/bitpack.c ${T}/lib/decapiwrapper.c ${T}/lib/decinfo.c
  ${T}/lib/decode.c ${T}/lib/dequant.c ${T}/lib/fragment.c ${T}/lib/huffdec.c
  ${T}/lib/idct.c ${T}/lib/info.c ${T}/lib/internal.c ${T}/lib/quant.c ${T}/lib/state.c)
find_package(PkgConfig REQUIRED)
pkg_check_modules(OGG REQUIRED ogg)
target_include_directories(theoradec PRIVATE ${T}/include ${T}/lib ${OGG_INCLUDE_DIRS})
target_compile_options(theoradec PRIVATE -ffast-math -fsigned-char -Wno-parentheses
  -Wno-shift-op-parentheses -Wno-shift-negative-value)
install(TARGETS theoradec ARCHIVE DESTINATION lib)
install(DIRECTORY ${T}/include/theora DESTINATION include)
file(WRITE "${CMAKE_BINARY_DIR}/theoradec.pc"
"prefix=${CMAKE_INSTALL_PREFIX}\nlibdir=\${prefix}/lib\nincludedir=\${prefix}/include\n\nName: theoradec\nDescription: Theora video decoder\nVersion: 1.1.1\nRequires: ogg\nLibs: -L\${libdir} -ltheoradec\nCflags: -I\${includedir}\n")
install(FILES "${CMAKE_BINARY_DIR}/theoradec.pc" DESTINATION lib/pkgconfig)
