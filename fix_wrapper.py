with open(".github/workflows/release.yml", "r") as f:
    y = f.read()

old_line = "          mv sdl2_repo android/app/src/main/cpp/SDL2"
new_line = "          rm -rf sdl2_repo/android-project\n          mv sdl2_repo android/app/src/main/cpp/SDL2"

y = y.replace(old_line, new_line)
with open(".github/workflows/release.yml", "w") as f:
    f.write(y)
print("Limpieza de android-project interno de SDL2 lista OK")
