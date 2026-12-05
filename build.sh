#!/usr/bin/env bash
# 构建 WebScreenSaver debug APK。
# 代理配置与 FlashLittle 重建工程相同：GRADLE_USER_HOME 指向 /home/hatch/.gradle，
# JAVA_TOOL_OPTIONS 把代理 -D 参数直接交给 Gradle Daemon 的 JVM。
set -euo pipefail
cd "$(dirname "$0")"

export JAVA_HOME="${JAVA_HOME:-/home/hatch/workspace/tools/jdk21}"
export ANDROID_HOME="${ANDROID_HOME:-/home/hatch/workspace/android-sdk}"
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-/home/hatch/.gradle}"

# 出口 MITM 代理的 CA 随 VM 更换而轮换，JDK cacerts 里是旧 CA 会导致
# Gradle 下载依赖时 PKIX signature check failed。构建前先按当前 bundle
# 刷新 truststore（指纹一致时跳过），再把 truststore 交给 Gradle 的 JVM。
if [ -x /home/hatch/workspace/android-sdk/refresh-egress-truststore.py ]; then
  python3 /home/hatch/workspace/android-sdk/refresh-egress-truststore.py
fi

EXTRA_OPTS=""
if [ -f /home/hatch/workspace/android-sdk/jvm_proxy_opts.txt ]; then
  EXTRA_OPTS="$(python3 -c "
import re
opts = open('/home/hatch/workspace/android-sdk/jvm_proxy_opts.txt').read().split()
opts = [t for t in opts if 'nonProxyHosts' not in t]
print(' '.join(opts))
")"
fi
if [ -f /home/hatch/workspace/android-sdk/egress-truststore.jks ]; then
  EXTRA_OPTS="$EXTRA_OPTS -Djavax.net.ssl.trustStore=/home/hatch/workspace/android-sdk/egress-truststore.jks -Djavax.net.ssl.trustStorePassword=changeit"
fi
export JAVA_TOOL_OPTIONS="-Djava.net.preferIPv4Stack=true $EXTRA_OPTS"

GRADLE_BIN="${GRADLE_BIN:-/home/hatch/workspace/gradle-8.7/bin/gradle}"
if [ ! -x "$GRADLE_BIN" ]; then
  GRADLE_BIN="gradle"
fi
exec "$GRADLE_BIN" assembleDebug --console=plain "$@"
