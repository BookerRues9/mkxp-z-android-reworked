NDK       := ${ANDROID_NDK_HOME}
TOOLCHAIN := $(NDK)/toolchains/llvm/prebuilt/${ARCH}
NPROC     := $(shell nproc 2>/dev/null || sysctl -n hw.ncpu 2>/dev/null || echo 4)

# Android platform API version to build:
# See https://apilevels.com/ for Android API versions.
# - 32-bit ABIs (armeabi-v7a, x86): API 19 (Android 4.4 KitKat), the lowest
#   level supported by NDK r25 and SDL 2.32.
# - 64-bit ABIs (arm64-v8a, x86_64): API 21 (Android 5.0), the first Android
#   release with 64-bit support.
# You can still override it: make API=21 ...

# Android CPU specific variables to build:
# (Default: ARMv7-A 32-bit)
# For ARMv7-A 32-bit:
# - HOST:   armv7a-linux-androideabi
# - TARGET: arm-linux-androideabi
# - ABI:    armeabi-v7a
# For ARMv8-A 64-bit:
# - HOST:   aarch64-linux-android
# - TARGET: aarch64-linux-android
# - ABI:    arm64-v8a
# For x86 32-bit:
# - HOST:   i686-linux-android
# - TARGET: i686-linux-android
# - ABI:    x86
# For x86_64 64-bit:
# - HOST:   x86_64-linux-android
# - TARGET: x86_64-linux-android
# - ABI:    x86_64
HOST   ?= armv7a-linux-androideabi
TARGET ?= arm-linux-androideabi
ABI    ?= armeabi-v7a

ifeq ($(ABI), arm64-v8a)
	API ?= 21
else ifeq ($(ABI), x86_64)
	API ?= 21
else
	API ?= 19
endif

# Shorthand: "make ABI=arm64-v8a" is enough, HOST/TARGET are derived from it.
ifeq ($(ABI), arm64-v8a)
	HOST   := aarch64-linux-android
	TARGET := aarch64-linux-android
else ifeq ($(ABI), x86)
	HOST   := i686-linux-android
	TARGET := i686-linux-android
else ifeq ($(ABI), x86_64)
	HOST   := x86_64-linux-android
	TARGET := x86_64-linux-android
else
	HOST   := armv7a-linux-androideabi
	TARGET := arm-linux-androideabi
endif

# Define directories
PREFIX            := $(HOST)$(API)
BUILD_PREFIX      := ${PWD}/build-$(ABI)
INCDIR            := $(BUILD_PREFIX)/include
LIBDIR            := $(BUILD_PREFIX)/lib
PKG_CONFIG_LIBDIR := $(BUILD_PREFIX)/lib/pkgconfig

ifneq (, ${MSYSTEM})
	RUBY_PREFIX := $(shell cygpath -m ${BUILD_PREFIX})
else ifneq (, $(findstring /cygdrive/,$(PATH)))
	RUBY_PREFIX := $(shell cygpath -m ${BUILD_PREFIX})
else
	RUBY_PREFIX := $(BUILD_PREFIX)
endif

# Toolchain tools
CC      := $(TOOLCHAIN)/bin/$(PREFIX)-clang
CXX     := $(TOOLCHAIN)/bin/$(PREFIX)-clang++
AS      := $(TOOLCHAIN)/bin/llvm-as
LD      := $(TOOLCHAIN)/bin/ld
AR      := $(TOOLCHAIN)/bin/llvm-ar
NM      := $(TOOLCHAIN)/bin/llvm-nm
OBJCOPY := $(TOOLCHAIN)/bin/llvm-objcopy
OBJDUMP := $(TOOLCHAIN)/bin/llvm-objdump
RANLIB  := $(TOOLCHAIN)/bin/llvm-ranlib
STRIP   := $(TOOLCHAIN)/bin/llvm-strip

# OpenSSL configure has own targets for Android building
ifeq ($(ABI), armeabi-v7a)
	OPENSSL_TARGET := android-arm
else ifeq ($(ABI), arm64-v8a)
	OPENSSL_TARGET := android-arm64
else ifeq ($(ABI), x86)
	OPENSSL_TARGET := android-x86
else ifeq ($(ABI), x86_64)
	OPENSSL_TARGET := android-x86_64
endif

# Some flags for each arch
ifeq ($(ABI), armeabi-v7a)
	CROSSFLAGS := -march=armv7-a -mthumb -mfpu=neon -mfloat-abi=softfp
else ifeq ($(ABI), arm64-v8a)
	CROSSFLAGS := -march=armv8-a
else ifeq ($(ABI), x86)
	# Android x86 ABI guarantees SSSE3
	CROSSFLAGS := -march=i686 -mssse3 -mfpmath=sse
else ifeq ($(ABI), x86_64)
	CROSSFLAGS := -march=x86-64 -msse4.2 -mpopcnt
endif

# NDK r24+ has no GNU assembler and pixman's hand written ARM assembly uses
# GNU-only syntax, so the C/intrinsics code paths are used on ARM instead.
PIXMAN_ASM_ARGS := --disable-arm-simd --disable-arm-neon --disable-arm-a64-neon

# 16 KB page alignment for every shared object (Android 15+ 16 KB devices)
PAGE_LDFLAGS := -Wl,-z,max-page-size=16384

# Compiler/linker flags (optimized, with debug info kept out of the libs)
CFLAGS      := -O2 -fPIC $(CROSSFLAGS) -DANDROID --sysroot=$(TOOLCHAIN)/sysroot -I$(INCDIR)
LDFLAGS     := -L$(LIBDIR) -lm -lz $(PAGE_LDFLAGS)
CLANG_FLAGS := -target $(TARGET) --gcc-toolchain $(TOOLCHAIN)

# CMake arguments
CMAKE_ARGS := \
	-DCMAKE_TOOLCHAIN_FILE="$(NDK)/build/cmake/android.toolchain.cmake" \
	-DCMAKE_SYSTEM_NAME=Android \
	-DCMAKE_SYSTEM_VERSION=$(API) \
	-DANDROID_PLATFORM=$(API) \
	-DANDROID_ABI=$(ABI) \
	-DCMAKE_ANDROID_ARCH_ABI=$(ABI) \
	-DANDROID_STL=c++_static \
	-DCMAKE_INSTALL_PREFIX="$(BUILD_PREFIX)" \
	-DCMAKE_PREFIX_PATH="$(BUILD_PREFIX)" \
	-DCMAKE_BUILD_TYPE=Release \
	-DCMAKE_SHARED_LINKER_FLAGS="$(PAGE_LDFLAGS)" \
	-G "Unix Makefiles"

# Autoconf environment variables
CONFIGURE_ENV := \
	CC="$(CC)" CXX="$(CXX)" AS="$(AS)" LD="$(LD)" AR="$(AR)" NM="$(NM)" \
	RANLIB="$(RANLIB)" STRIP="$(STRIP)" OBJCOPY="$(OBJCOPY)" OBJDUMP="$(OBJDUMP)" \
	CFLAGS="$(CFLAGS)" LDFLAGS="$(LDFLAGS)" CLANG_FLAGS="$(CLANG_FLAGS)" \
	PKG_CONFIG_LIBDIR="$(PKG_CONFIG_LIBDIR)"

# Autoconf arguments
CONFIGURE_ARGS := --host=$(HOST) --prefix="$(BUILD_PREFIX)"

# OpenSSL's Configure looks for the NDK through these variables
export ANDROID_NDK_ROOT := $(NDK)
export ANDROID_NDK_HOME := $(NDK)
export PATH := $(TOOLCHAIN)/bin:$(PATH)

# Only Android 8.0 Oreo and higher can have some POSIX functions like:
# getpwent(), setpwent(), endpwent(), nl_langinfo(), and nl_langinfo_l()
ifeq ($(shell test $(API) -ge 26; echo $$?), 1)
	CONFIGURE_ARGS += ac_cv_header_pwd_h=no ac_cv_header_langinfo_h=no
endif

# OpenAL CMake arguments to build
# OpenSL ES is the backend available on every Android version we support
# (AAudio/Oboe needs Android 8+, so it is left disabled).
OPENAL_CONFIGURE_ARGS := \
	-DALSOFT_REQUIRE_OPENSL=ON \
	-DALSOFT_BACKEND_OBOE=OFF \
	-DALSOFT_EXAMPLES=OFF \
	-DALSOFT_UTILS=OFF \
	-DALSOFT_INSTALL_CONFIG=OFF \
	-DALSOFT_INSTALL_HRTF_DATA=OFF \
	-DALSOFT_INSTALL_AMBDEC_PRESETS=OFF \
	-DALSOFT_INSTALL_EXAMPLES=OFF \
	-DALSOFT_INSTALL_UTILS=OFF

# Ruby configure arguments to build
RUBY_CONFIGURE_ARGS := \
	--prefix="$(RUBY_PREFIX)" \
	--with-openssl-dir="$(RUBY_PREFIX)" \
	--enable-shared \
	--enable-static \
	--enable-install-static-library \
	--disable-install-doc \
	--disable-rubygems \
	--with-static-linked-ext \
	--with-out-ext=readline,dbm,gdbm,win32,win32ole,fiddle \
	--without-gmp

CONFIGURE := $(CONFIGURE_ENV) ./configure $(CONFIGURE_ARGS)
CMAKE     := $(CONFIGURE_ENV) cmake .. $(CMAKE_ARGS)


.PHONY: all init clean cpufeatures pixman iconv openal openssl ruby clean-pixman clean-iconv clean-openal clean-openssl clean-ruby

default: all


# -------------------- Android CPU features --------------------
cpufeatures: init $(LIBDIR)/libcpufeatures.a

$(LIBDIR)/libcpufeatures.a: $(LIBDIR)/cpu-features.o
	$(AR) rc $(LIBDIR)/libcpufeatures.a $(LIBDIR)/cpu-features.o

$(LIBDIR)/cpu-features.o:
	$(CC) $(CFLAGS) -c $(NDK)/sources/android/cpufeatures/cpu-features.c -o $(LIBDIR)/cpu-features.o -Wall -Wextra

# -------------------- Pixman --------------------
pixman: init cpufeatures $(LIBDIR)/libpixman-1.a

$(LIBDIR)/libpixman-1.a: pixman/Makefile
	cd pixman; make -j$(NPROC); make install

pixman/Makefile: pixman/configure
	cd pixman; $(CONFIGURE_ENV) \
	CFLAGS="$(CFLAGS) -I$(NDK)/sources/android/cpufeatures" \
	LDFLAGS="$(LDFLAGS) -lcpufeatures" \
	./configure $(CONFIGURE_ARGS) --enable-static=true --enable-shared=false \
	--disable-arm-iwmmxt --disable-arm-iwmmxt2 --disable-gtk --disable-libpng \
	$(PIXMAN_ASM_ARGS)

pixman/configure: pixman/configure.ac
	cd pixman; autoreconf -i

# -------------------- iconv --------------------
iconv: init $(LIBDIR)/libiconv.a

$(LIBDIR)/libiconv.a: libiconv/Makefile
	cd libiconv; make -j$(NPROC); make install

libiconv/Makefile: libiconv/configure
	cd libiconv; $(CONFIGURE) --enable-static=true --enable-shared=false

# -------------------- OpenAL --------------------
openal: init $(LIBDIR)/libopenal.so

$(LIBDIR)/libopenal.so: openal/cmakebuild/Makefile
	cd openal/cmakebuild; make -j$(NPROC); make install

openal/cmakebuild/Makefile: openal/CMakeLists.txt
	cd openal; mkdir cmakebuild; cd cmakebuild; \
	$(CMAKE) -DLIBTYPE=SHARED $(OPENAL_CONFIGURE_ARGS)

# -------------------- OpenSSL --------------------
openssl: init $(LIBDIR)/libssl.a

$(LIBDIR)/libssl.a: openssl/Makefile
	cd openssl; make -j$(NPROC); make install_sw

openssl/Makefile: openssl/Configure
	cd openssl; CFLAGS="-Wno-macro-redefined -O2 -fPIC" ./Configure $(OPENSSL_TARGET) \
	no-shared no-tests no-docs no-apps -D__ANDROID_API__=$(API) \
	--prefix="$(BUILD_PREFIX)" --libdir=lib --openssldir="$(BUILD_PREFIX)"

# -------------------- Ruby --------------------
ruby: init openssl $(LIBDIR)/libruby.so

# LIBRUBY_SONAME: Android only packages "libruby.so", so the SONAME must not
# carry a version suffix (Ruby would use libruby.so.3.1).
$(LIBDIR)/libruby.so: ruby/Makefile
	cd ruby; make -j$(NPROC) LIBRUBY_SONAME=libruby.so; make install LIBRUBY_SONAME=libruby.so

ruby/Makefile: ruby/configure
	cd ruby; DLDFLAGS="-Wl,-soname,libruby.so $(PAGE_LDFLAGS)" LIBS="-latomic" \
	$(CONFIGURE) $(RUBY_CONFIGURE_ARGS)

ruby/configure: ruby/configure.ac
	cd ruby; autoreconf -i


init:
	@mkdir -p $(LIBDIR) $(INCDIR)

clean-pixman:
	-cd pixman; make clean; rm Makefile; rm configure

clean-iconv:
	-cd libiconv; make clean; rm Makefile

clean-openal:
	-cd openal; rm -rf cmakebuild

clean-openssl:
	-cd openssl; make clean; rm Makefile

clean-ruby:
	-cd ruby; make clean; rm Makefile; rm configure

clean: clean-pixman clean-iconv clean-openal clean-openssl clean-ruby

all: pixman iconv openal openssl ruby
