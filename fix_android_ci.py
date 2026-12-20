with open(".github/workflows/release.yml", "r") as f:
    y = f.read()

old_cmd = '''      - name: Compilar y Empaquetar PrettaDS.apk
        run: |
          cd android
          gradle assembleDebug
          cp app/build/outputs/apk/debug/app-debug.apk ../PrettaDS-v1.2.0-Android.apk'''

new_cmd = '''      - name: Compilar y Empaquetar PrettaDS.apk
        run: |
          echo "sdk.dir=$ANDROID_HOME" > android/local.properties
          cd android
          gradle assembleDebug --no-daemon --stacktrace
          cp app/build/outputs/apk/debug/app-debug.apk ../PrettaDS-v1.2.1-Android.apk'''

y = y.replace(old_cmd, new_cmd)
y = y.replace("PrettaDS-v1.2.0-Android.apk", "PrettaDS-v1.2.1-Android.apk")
y = y.replace("PrettaDS-v1.2.0-Windows", "PrettaDS-v1.2.1-Windows")
y = y.replace("PrettaDS-v1.2.0-Linux", "PrettaDS-v1.2.1-Linux")

with open(".github/workflows/release.yml", "w") as f:
    f.write(y)
print("Configuracion Android SDK/Gradle para APK lista OK")
