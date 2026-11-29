# mkxp-z for the platforms without the Android Java launcher:
#   Linux (PC, phones, tablets: Mobian, postmarketOS, Ubuntu Touch, ...)
#   iOS / iPadOS
#
# The engine sources are the same ones the Android app builds
# (app/jni/mkxp-z); src/portable adds the game picker, touch controls and
# the OneShot bridge that the Java side does on Android.
#
# Linux:  platforms/linux/build.sh     (builds Ruby + SDL_sound, then this)
# iOS:    platforms/ios/build.sh       (builds every dependency, then this)

cmake_minimum_required(VERSION 3.16)
project(mkxpz C CXX)

set(ENGINE "${CMAKE_CURRENT_SOURCE_DIR}/../app/jni/mkxp-z")
set(MKXPZ_DEPS_PREFIX "" CACHE PATH "Prefix with Ruby (and on iOS every other library)")
option(MKXPZ_MINIFFI "Win32API emulation through dlsym (not on iOS)" ON)

set(CMAKE_CXX_STANDARD 14)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
if(NOT CMAKE_BUILD_TYPE)
  set(CMAKE_BUILD_TYPE Release)
endif()

# ---------------------------------------------------------------- assets
set(XXD_DIR "${CMAKE_BINARY_DIR}/xxd")
file(GLOB ASSET_FILES "${ENGINE}/assets/*")
file(GLOB SHADER_FILES "${ENGINE}/shader/*")
set(XXD_OUT)
foreach(f ${ASSET_FILES} ${SHADER_FILES})
  get_filename_component(name "${f}" NAME)
  get_filename_component(dir "${f}" DIRECTORY)
  get_filename_component(sub "${dir}" NAME)          # assets | shader
  string(MAKE_C_IDENTIFIER "${sub}/${name}" sym)
  set(out "${XXD_DIR}/${sub}/${name}.xxd")
  add_custom_command(OUTPUT "${out}"
    COMMAND ${CMAKE_COMMAND} -E make_directory "${XXD_DIR}/${sub}"
    COMMAND ${CMAKE_COMMAND} -DIN=${f} -DOUT=${out} -DNAME=${sym} -P "${CMAKE_CURRENT_SOURCE_DIR}/cmake/xxd.cmake"
    DEPENDS "${f}" VERBATIM)
  list(APPEND XXD_OUT "${out}")
endforeach()
add_custom_target(xxd DEPENDS ${XXD_OUT})

# --------------------------------------------------------------- sources
set(SRC
  src/main.cpp src/config.cpp src/eventthread.cpp src/sharedstate.cpp src/settingsmenu.cpp
  src/etc/etc.cpp src/etc/table.cpp
  src/audio/audio.cpp src/audio/audiostream.cpp src/audio/fluid-fun.cpp src/audio/soundemitter.cpp
  src/audio/alstream.cpp src/audio/sdlsoundsource.cpp src/audio/vorbissource.cpp src/audio/midisource.cpp
  src/theoraplay/theoraplay.c
  src/display/graphics.cpp src/display/viewport.cpp src/display/bitmap.cpp src/display/sprite.cpp
  src/display/plane.cpp src/display/font.cpp src/display/tilemap.cpp src/display/tilemapvx.cpp
  src/display/autotiles.cpp src/display/autotilesvx.cpp src/display/window.cpp src/display/windowvx.cpp
  src/display/gl/gl-fun.cpp src/display/gl/gl-meta.cpp src/display/gl/gl-debug.cpp src/display/gl/glstate.cpp
  src/display/gl/scene.cpp src/display/gl/shader.cpp src/display/gl/texpool.cpp src/display/gl/tileatlas.cpp
  src/display/gl/tileatlasvx.cpp src/display/gl/tilequad.cpp src/display/gl/vertex.cpp
  src/display/libnsgif/libnsgif.c src/display/libnsgif/lzw.c
  src/input/input.cpp src/input/keybindings.cpp
  src/filesystem/filesystem.cpp src/filesystem/filesystemImpl.cpp
  src/system/systemImpl.cpp src/util/iniconfig.cpp
  src/net/net.cpp src/net/LUrlParser.cpp src/crypto/rgssad.cpp
  src/portable/platform.cpp src/portable/gamepicker.cpp src/portable/touchoverlay.cpp
  src/portable/exeicon.cpp
  binding/binding-mri.cpp binding/binding-util.cpp binding/etc-binding.cpp binding/table-binding.cpp
  binding/filesystem-binding.cpp binding/input-binding.cpp binding/audio-binding.cpp
  binding/graphics-binding.cpp binding/bitmap-binding.cpp binding/plane-binding.cpp
  binding/sprite-binding.cpp binding/font-binding.cpp binding/tilemap-binding.cpp
  binding/tilemapvx-binding.cpp binding/viewport-binding.cpp binding/window-binding.cpp
  binding/windowvx-binding.cpp binding/cusl-binding.cpp binding/http-binding.cpp
  binding/module_rpg.cpp binding/portable-binding.cpp)
if(MKXPZ_MINIFFI)
  list(APPEND SRC binding/miniffi.cpp binding/miniffi-binding.cpp)
endif()
list(TRANSFORM SRC PREPEND "${ENGINE}/")

if(IOS)
  add_executable(mkxpz MACOSX_BUNDLE ${SRC} ${MKXPZ_IOS_EXTRA_SOURCES})
else()
  add_executable(mkxpz ${SRC})
endif()
add_dependencies(mkxpz xxd)
set_target_properties(mkxpz PROPERTIES OUTPUT_NAME mkxp-z)

target_include_directories(mkxpz PRIVATE
  "${XXD_DIR}/assets" "${XXD_DIR}/shader"
  "${ENGINE}/src" "${ENGINE}/src/audio" "${ENGINE}/src/theoraplay" "${ENGINE}/src/crypto"
  "${ENGINE}/src/display" "${ENGINE}/src/display/gl" "${ENGINE}/src/display/libnsgif"
  "${ENGINE}/src/etc" "${ENGINE}/src/filesystem" "${ENGINE}/src/input" "${ENGINE}/src/net"
  "${ENGINE}/src/system" "${ENGINE}/src/util" "${ENGINE}")

target_compile_definitions(mkxpz PRIVATE
  GLES2_HEADER MKXPZ_PORTABLE MKXPZ_VERSION="2.4" MKXPZ_INIT_GL_LATER MKXPZ_SSL)
if(MKXPZ_MINIFFI)
  target_compile_definitions(mkxpz PRIVATE MKXPZ_MINIFFI)
endif()
if(IOS)
  target_compile_definitions(mkxpz PRIVATE MKXPZ_IOS GLES_SILENCE_DEPRECATION)
endif()
target_compile_options(mkxpz PRIVATE
  "$<$<COMPILE_LANGUAGE:CXX>:SHELL:-include cstdint>"
  "$<$<COMPILE_LANGUAGE:CXX>:SHELL:-include climits>"
  -Wno-undefined-var-template -Wno-deprecated-declarations -Wno-unused-result)

# ------------------------------------------------------------ libraries
find_package(PkgConfig REQUIRED)
if(MKXPZ_DEPS_PREFIX)
  set(ENV{PKG_CONFIG_PATH} "${MKXPZ_DEPS_PREFIX}/lib/pkgconfig:$ENV{PKG_CONFIG_PATH}")
  list(PREPEND CMAKE_PREFIX_PATH "${MKXPZ_DEPS_PREFIX}")
endif()

set(PC_STATIC)
if(IOS)
  set(PC_STATIC _STATIC)   # use the Libs.private of every .pc
endif()

pkg_check_modules(DEPS REQUIRED IMPORTED_TARGET
  sdl2 SDL2_image SDL2_ttf SDL2_sound openal physfs pixman-1 vorbisfile vorbis ogg theoradec
  uchardet openssl zlib)
if(IOS)
  # static libraries: every Libs.private too. "-framework X" pairs become
  # one item each, or CMake's de-duplication breaks them apart.
  target_include_directories(mkxpz PRIVATE ${DEPS_STATIC_INCLUDE_DIRS})
  target_compile_options(mkxpz PRIVATE ${DEPS_STATIC_CFLAGS_OTHER})
  set(_flags)
  set(_fw FALSE)
  foreach(f ${DEPS_STATIC_LDFLAGS})
    if(_fw)
      list(APPEND _flags "-Wl,-framework,${f}")
      set(_fw FALSE)
    elseif(f STREQUAL "-framework")
      set(_fw TRUE)
    elseif(f MATCHES "^-Wl,-framework,")
      list(APPEND _flags "${f}")
    else()
      list(APPEND _flags "${f}")
    endif()
  endforeach()
  target_link_libraries(mkxpz PRIVATE ${_flags})
else()
  target_link_libraries(mkxpz PRIVATE PkgConfig::DEPS)
endif()

# OpenAL Soft before 1.20 names the device struct ALCdevice_struct
if(DEPS_openal_VERSION AND DEPS_openal_VERSION VERSION_LESS 1.20)
  target_compile_definitions(mkxpz PRIVATE MKXPZ_ALCDEVICE=ALCdevice_struct)
else()
  target_compile_definitions(mkxpz PRIVATE MKXPZ_ALCDEVICE=ALCdevice)
endif()

# Ruby: mkxp-z's fork, built with every extension linked in
pkg_search_module(RUBY REQUIRED ruby-3.1-static ruby-3.1)
target_include_directories(mkxpz PRIVATE ${RUBY_INCLUDE_DIRS})
find_library(RUBY_STATIC_LIB NAMES ruby-static ruby.3.1-static
  PATHS "${MKXPZ_DEPS_PREFIX}/lib" NO_DEFAULT_PATH)
# Extensions (zlib, openssl...) and encodings (Shift_JIS...) linked in;
# platforms/ruby-ext.py collects them after the Ruby build. The two init
# objects go first so they replace libruby's dummy Init_ext / Init_enc.
set(RUBY_EXT_DIR "${MKXPZ_DEPS_PREFIX}/lib")
if(RUBY_STATIC_LIB AND EXISTS "${RUBY_EXT_DIR}/ruby-extinit.o")
  # as object files of the target (link items may be repeated by CMake)
  set_source_files_properties("${RUBY_EXT_DIR}/ruby-extinit.o" "${RUBY_EXT_DIR}/ruby-encinit.o"
    PROPERTIES EXTERNAL_OBJECT TRUE GENERATED TRUE)
  target_sources(mkxpz PRIVATE "${RUBY_EXT_DIR}/ruby-extinit.o" "${RUBY_EXT_DIR}/ruby-encinit.o")
  target_link_libraries(mkxpz PRIVATE "${RUBY_EXT_DIR}/libruby-exts.a")
  file(READ "${RUBY_EXT_DIR}/ruby-ext-libs.txt" RUBY_EXT_LIBS)
  separate_arguments(RUBY_EXT_LIBS UNIX_COMMAND "${RUBY_EXT_LIBS}")
  list(REMOVE_ITEM RUBY_EXT_LIBS -lutil)   # pty only; not on iOS
  set(RUBY_EXT_LIBS_AFTER ${RUBY_EXT_LIBS})
endif()
if(RUBY_STATIC_LIB)
  target_link_libraries(mkxpz PRIVATE "${RUBY_STATIC_LIB}")
  pkg_get_variable(RUBY_MAINLIBS ${RUBY_MODULE_NAME} MAINLIBS)
  separate_arguments(RUBY_MAINLIBS UNIX_COMMAND "${RUBY_MAINLIBS}")
  list(REMOVE_DUPLICATES RUBY_MAINLIBS)
  target_link_libraries(mkxpz PRIVATE ${RUBY_EXT_LIBS_AFTER} ${RUBY_MAINLIBS})
else()
  target_link_libraries(mkxpz PRIVATE ${RUBY_LINK_LIBRARIES})
endif()

if(IOS)
  # SDL provides main() (UIApplicationMain) and calls our main as SDL_main
  find_library(SDL2MAIN_LIB SDL2main PATHS "${MKXPZ_DEPS_PREFIX}/lib" NO_DEFAULT_PATH)
  if(SDL2MAIN_LIB)
    target_link_libraries(mkxpz PRIVATE "${SDL2MAIN_LIB}")
  endif()
  set_target_properties(mkxpz PROPERTIES
    XCODE_ATTRIBUTE_CODE_SIGNING_ALLOWED NO
    XCODE_ATTRIBUTE_TARGETED_DEVICE_FAMILY "1,2")
  target_link_libraries(mkxpz PRIVATE
    "-framework UIKit" "-framework Foundation" "-framework CoreGraphics" "-framework QuartzCore"
    "-framework OpenGLES" "-framework GameController" "-framework CoreMotion" "-framework CoreHaptics"
    "-framework AVFoundation" "-framework AudioToolbox" "-framework CoreAudio" "-framework Metal"
    "-framework CoreBluetooth" "-framework CoreFoundation" "-framework Security" "-framework CoreText"
    "-framework ImageIO" "-framework MobileCoreServices" "-framework UniformTypeIdentifiers" iconv)
else()
  find_package(Threads REQUIRED)
  target_link_libraries(mkxpz PRIVATE Threads::Threads ${CMAKE_DL_LIBS} m)
  set_target_properties(mkxpz PROPERTIES INSTALL_RPATH "$ORIGIN/../lib")
endif()

# --------------------------------------------------------------- install
if(NOT IOS)
  include(GNUInstallDirs)
  set(APPSRC "${CMAKE_CURRENT_SOURCE_DIR}/../app/src/main")
  install(TARGETS mkxpz RUNTIME DESTINATION bin)
  install(DIRECTORY "${APPSRC}/assets/oneshot" "${APPSRC}/assets/patches" DESTINATION share/mkxp-z)
  install(FILES "${CMAKE_CURRENT_SOURCE_DIR}/linux/mkxp-z.desktop" DESTINATION share/applications)
  install(FILES "${ENGINE}/assets/icon.png" DESTINATION share/icons/hicolor/256x256/apps RENAME mkxp-z.png)
  install(FILES "${ENGINE}/COPYING" DESTINATION share/doc/mkxp-z)
endif()
