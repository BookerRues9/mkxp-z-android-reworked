LOCAL_PATH := $(call my-dir)/ruby
LOCAL_BUILD_PATH := $(call my-dir)/build-$(TARGET_ARCH_ABI)

include $(CLEAR_VARS)

LOCAL_MODULE := ruby

# Ruby installs its config.h in an arch specific folder whose name depends on
# the host triple (e.g. aarch64-linux-android-android), so find it.
RUBY_INC := $(LOCAL_BUILD_PATH)/include/ruby-3.1.0
RUBY_ARCH_INC := $(firstword $(wildcard $(RUBY_INC)/*-android*))

LOCAL_C_INCLUDES := $(RUBY_INC) $(RUBY_ARCH_INC)
LOCAL_EXPORT_C_INCLUDES := $(RUBY_INC) $(RUBY_ARCH_INC)

LOCAL_SRC_FILES := $(LOCAL_BUILD_PATH)/lib/libruby.so

include $(PREBUILT_SHARED_LIBRARY)
