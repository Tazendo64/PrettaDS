with open(".github/workflows/release.yml", "r") as f:
    y = f.read()

old_gradle = '''      - name: Compilar y Empaquetar PrettaDS.apk
        run: |
          cd android
          gradle wrapper --gradle-version 8.5
          ./gradlew assembleDebug'''

new_gradle = '''      - name: Setup Gradle
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: 8.5
      - name: Compilar y Empaquetar PrettaDS.apk
        run: |
          cd android
          gradle assembleDebug'''

y = y.replace(old_gradle, new_gradle)
with open(".github/workflows/release.yml", "w") as f:
    f.write(y)
print("Setup Gradle v4 configurado OK")
