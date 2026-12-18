# Compilar en Linux (sin sudo)

SDK de Android en `~/Android/Sdk`, JDK 21 del sistema (funciona con AGP 8.7.3).

```sh
# 1. Command-line tools (checksum SHA-1 verificado contra repository2-3.xml de Google)
curl -LO https://dl.google.com/android/repository/commandlinetools-linux-17093898_latest.zip
sha1sum commandlinetools-linux-17093898_latest.zip   # 004febf4fc1c08a429c3a8bb9811ce5b48c69652
unzip -q commandlinetools-linux-*.zip -d /tmp/cl
mkdir -p ~/Android/Sdk/cmdline-tools && mv /tmp/cl/cmdline-tools ~/Android/Sdk/cmdline-tools/latest

# 2. Licencias y paquetes
export ANDROID_HOME=~/Android/Sdk
yes | $ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager --licenses
$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager "platforms;android-35" "build-tools;34.0.0" "build-tools;35.0.0"

# 3. local.properties (ignorado por git)
echo "sdk.dir=$HOME/Android/Sdk" > local.properties

# 4. Compilar y probar (gradlew no es ejecutable en el repo: usar sh)
sh ./gradlew --console=plain assembleDebug testDebugUnitTest
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. Firma: `~/.android/debug.keystore` automático.

## APK de prueba junto a la app real

```sh
sh ./gradlew assembleDebug -PtestSuffix=.test
```

Genera `com.dremarc.grokbot.test` con nombre "Z4firo test" (mismo APK path). Sin la propiedad,
applicationId, nombre, targetSdk y firma no cambian.
