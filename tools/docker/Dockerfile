# Build environment for mkxp-z Android: works the same on Windows, macOS
# and Linux (Docker Desktop / Podman). The Android SDK packages (NDK,
# platform, build tools) are installed at build time from deps.json into a
# volume, so this image does not need rebuilding when versions change.
FROM ubuntu:24.04

ARG JDK_VERSION=21
ARG HOST_RUBY=3.1.6
ARG CMDLINE_TOOLS=13114758

ENV DEBIAN_FRONTEND=noninteractive \
    ANDROID_HOME=/opt/android-sdk \
    ANDROID_SDK_ROOT=/opt/android-sdk \
    GRADLE_USER_HOME=/opt/gradle-home \
    PATH=/opt/ruby/bin:/opt/cmdline-tools/bin:$PATH

RUN apt-get update && apt-get install -y --no-install-recommends \
      build-essential cmake autoconf automake libtool pkg-config bison xxd \
      wget curl git unzip zip python3 ca-certificates \
      openjdk-${JDK_VERSION}-jdk-headless \
      libssl-dev libyaml-dev zlib1g-dev libffi-dev libreadline-dev \
    && rm -rf /var/lib/apt/lists/*

# Host Ruby (same minor version as the Ruby we cross-compile)
RUN git clone --depth 1 https://github.com/rbenv/ruby-build /tmp/ruby-build \
    && /tmp/ruby-build/bin/ruby-build ${HOST_RUBY} /opt/ruby \
    && rm -rf /tmp/ruby-build

# Android command line tools (sdkmanager)
RUN wget -q https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_TOOLS}_latest.zip -O /tmp/clt.zip \
    && unzip -q /tmp/clt.zip -d /opt \
    && rm /tmp/clt.zip

# git refuses to work in a bind-mounted repo owned by another user
RUN git config --system --add safe.directory '*'

WORKDIR /src
