# mkxp-z Android - ndk-build application settings
#
# All four Android ABIs are built. 32-bit ABIs target Android 4.4 (API 19),
# 64-bit ABIs are automatically raised to API 21 by the NDK (first release
# with 64-bit support).
APP_ABI      := armeabi-v7a arm64-v8a x86 x86_64
APP_PLATFORM := android-19

# Release optimizations (was "debug" before, which disabled all optimizations)
APP_OPTIM := release

# Static libc++: every .so we ship is built by us, so all of them are
# 16 KB aligned. (The prebuilt libc++_shared.so of NDK r25 is not.)
APP_STL      := c++_static
APP_CPPFLAGS := -std=c++14 -frtti -fexceptions
APP_CFLAGS   := -O2 -fno-strict-aliasing -ffunction-sections -fdata-sections

# 16 KB page size support (Android 15+ devices with 16 KB pages).
# NDK r25 does not do this by default, so force 16 KB ELF segment alignment.
APP_LDFLAGS := -Wl,-z,max-page-size=16384 -Wl,--gc-sections
