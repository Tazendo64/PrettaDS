with open(".github/workflows/release.yml", "r") as f:
    y = f.read()

old_apk_step = '''      - name: Compilar y Empaquetar PrettaDS.apk
        run: |
          echo "sdk.dir=$ANDROID_HOME" > android/local.properties
          cd android
          gradle assembleDebug --no-daemon --stacktrace
          cp app/build/outputs/apk/debug/app-debug.apk ../PrettaDS-v1.2.1-Android.apk'''

new_apk_step = '''      - name: Compilar, Alinear y Firmar (v2/v3) PrettaDS.apk
        run: |
          echo "sdk.dir=$ANDROID_HOME" > android/local.properties
          cd android
          gradle assembleRelease --no-daemon --stacktrace
          BUILD_TOOLS=$(ls -d $ANDROID_HOME/build-tools/* | sort -V | tail -n 1)
          keytool -genkeypair -v -keystore prettads.jks -alias prettads -keyalg RSA -keysize 2048 -validity 10000 -storepass prettads123 -keypass prettads123 -dname "CN=Tazendo64, OU=PrettaDS, O=PrettaDS, L=Belen, S=Heredia, C=CR"
          $BUILD_TOOLS/zipalign -p -f 4 app/build/outputs/apk/release/app-release-unsigned.apk app-aligned.apk
          $BUILD_TOOLS/apksigner sign --ks prettads.jks --ks-key-alias prettads --ks-pass pass:prettads123 --key-pass pass:prettads123 --out ../PrettaDS-v1.2.2-Android.apk app-aligned.apk
          $BUILD_TOOLS/apksigner verify --verbose ../PrettaDS-v1.2.2-Android.apk'''

y = y.replace(old_apk_step, new_apk_step)
y = y.replace("PrettaDS-v1.2.1-Android.apk", "PrettaDS-v1.2.2-Android.apk")
y = y.replace("PrettaDS-v1.2.1-Windows", "PrettaDS-v1.2.2-Windows")
y = y.replace("PrettaDS-v1.2.1-Linux", "PrettaDS-v1.2.2-Linux")

with open(".github/workflows/release.yml", "w") as f:
    f.write(y)
print("Firma v2/v3 y zipalign configurados en GitHub Actions OK")
