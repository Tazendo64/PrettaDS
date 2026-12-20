with open(".github/workflows/release.yml", "r") as f:
    y = f.read()

y = y.replace("actions/checkout@v4", "actions/checkout@v5")
y = y.replace("actions/upload-artifact@v4", "actions/upload-artifact@v5")
y = y.replace("actions/download-artifact@v4", "actions/download-artifact@v5")

old_step = "    steps:\n      - uses: actions/download-artifact@v5"
new_step = "    steps:\n      - uses: actions/checkout@v5\n      - uses: actions/download-artifact@v5"
y = y.replace(old_step, new_step)

with open(".github/workflows/release.yml", "w") as f:
    f.write(y)
print("Workflow de GitHub Releases corregido y actualizado a v5 OK")
