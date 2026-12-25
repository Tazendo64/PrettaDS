#!/usr/bin/env python3
"""Parchea el smali desensamblado del APK para:
 - enganchar el editor visual de controles,
 - evitar cierres/crash al cambiar BIOS/ROM,
 - delegar importacion de BIOS y preparacion de ROM a copias atomicas sin cache.
Uso: python3 scripts/patch_smali.py <dir_smali>
"""
import os
import re
import sys

root = sys.argv[1]


def load(rel):
    p = os.path.join(root, rel)
    with open(p, 'r', encoding='utf-8') as f:
        return p, f.read()


def save(p, s):
    with open(p, 'w', encoding='utf-8') as f:
        f.write(s)


def replace_once(s, old, new, label):
    assert s.count(old) == 1, f'{label}: esperada 1 coincidencia, encontradas {s.count(old)}'
    return s.replace(old, new, 1)


def replace_method_body(s, header, body, label):
    i = s.find(header)
    assert i >= 0, f'{label}: metodo no encontrado'
    j = s.find('.end method', i)
    assert j >= 0, f'{label}: .end method no encontrado'
    return s[:i] + header + body + s[j:]


# ---------------------------------------------------------------- PrettaInputManager
p, s = load('com/prettads/emu/PrettaInputManager.smali')
s = replace_method_body(
    s,
    '.method public final showInputConfigDialog(Landroid/content/Context;)V',
    '\n'
    '    .locals 1\n'
    '\n'
    '    const-string v0, "ctx"\n'
    '\n'
    '    invoke-static {p1, v0}, Lkotlin/jvm/internal/Intrinsics;->checkNotNullParameter(Ljava/lang/Object;Ljava/lang/String;)V\n'
    '\n'
    '    invoke-static {p1}, Lcom/prettads/emu/PrettaControlEditor;->open(Landroid/content/Context;)V\n'
    '\n'
    '    return-void\n',
    'showInputConfigDialog',
)
# Accesores para el editor (hwMask y wifiMask son privados en el objeto Kotlin).
s += '''
.method public static final getLiveMask()I
    .locals 2

    sget v0, Lcom/prettads/emu/PrettaInputManager;->hwMask:I

    sget v1, Lcom/prettads/emu/PrettaInputManager;->wifiMask:I

    or-int v0, v0, v1

    return v0
.end method

.method public static final resetHwMask()V
    .locals 1

    const/4 v0, 0x0

    sput v0, Lcom/prettads/emu/PrettaInputManager;->hwMask:I

    return-void
.end method
'''
save(p, s)

# ---------------------------------------------------------------- PrettaCoreBridge
p, s = load('com/prettads/emu/PrettaCoreBridge.smali')
s = replace_method_body(
    s,
    '.method public final prepareLocalRom(Landroid/content/Context;Ljava/lang/String;Ljava/lang/String;)Ljava/io/File;',
    '\n'
    '    .locals 1\n'
    '\n'
    '    invoke-static {p1, p2, p3}, Lcom/prettads/emu/PrettaStability;->prepareLocalRomFresh(Landroid/content/Context;Ljava/lang/String;Ljava/lang/String;)Ljava/io/File;\n'
    '\n'
    '    move-result-object v0\n'
    '\n'
    '    return-object v0\n',
    'prepareLocalRom',
)
save(p, s)

# ---------------------------------------------------------------- PrettaBiosManager
p, s = load('com/prettads/emu/PrettaBiosManager.smali')
s = replace_method_body(
    s,
    '.method public final importSingleBiosUri(Landroid/content/Context;Landroid/net/Uri;)Ljava/lang/String;',
    '\n'
    '    .locals 1\n'
    '\n'
    '    invoke-static {p1, p2}, Lcom/prettads/emu/PrettaStability;->importBiosSafely(Landroid/content/Context;Landroid/net/Uri;)Ljava/lang/String;\n'
    '\n'
    '    move-result-object v0\n'
    '\n'
    '    return-object v0\n',
    'importSingleBiosUri',
)
save(p, s)

# ---------------------------------------------------------------- GamePlayActivity
p, s = load('com/prettads/emu/GamePlayActivity.smali')
s = replace_once(
    s,
    '''    .line 46
    new-instance v0, Lcom/prettads/emu/GamePlayActivity$$ExternalSyntheticLambda6;

    invoke-direct {v0, p1}, Lcom/prettads/emu/GamePlayActivity$$ExternalSyntheticLambda6;-><init>(Ljava/io/File;)V

    invoke-static {v0}, Ljava/lang/Thread;->setDefaultUncaughtExceptionHandler(Ljava/lang/Thread$UncaughtExceptionHandler;)V''',
    '''    .line 46
    invoke-static {p0}, Lcom/prettads/emu/PrettaStability;->installSafeHandler(Landroid/app/Activity;)V''',
    'installSafeHandler',
)
# Doble nativeUnload (exitGameCleanly + onDestroy) -> unloadOnce
unload_old = '''    sget-object v0, Lcom/prettads/emu/PrettaCoreBridge;->INSTANCE:Lcom/prettads/emu/PrettaCoreBridge;

    invoke-virtual {v0}, Lcom/prettads/emu/PrettaCoreBridge;->nativeUnload()V'''
assert s.count(unload_old) == 2, f'unloadOnce: esperadas 2, {s.count(unload_old)}'
s = s.replace(unload_old, '''    invoke-static {p0}, Lcom/prettads/emu/PrettaStability;->unloadOnce(Landroid/app/Activity;)V''')
# Fallo al cargar ROM/BIOS: mostrar dialogo en vez de cerrar la app
fail_old = '''    .line 154
    invoke-virtual {p1}, Lcom/prettads/emu/GamePlayActivity;->finish()V'''
s = replace_once(
    s,
    fail_old,
    '''    .line 154
    invoke-static {p1, p2}, Lcom/prettads/emu/PrettaStability;->showLoadError(Landroid/app/Activity;Ljava/lang/CharSequence;)V''',
    'showLoadError',
)
empty_old = '''    .line 61
    invoke-virtual {p0}, Lcom/prettads/emu/GamePlayActivity;->finish()V'''
s = replace_once(
    s,
    empty_old,
    '''    .line 61
    invoke-static {p0, v0}, Lcom/prettads/emu/PrettaStability;->showLoadError(Landroid/app/Activity;Ljava/lang/CharSequence;)V''',
    'emptyUriError',
)
save(p, s)

print('OK: smali parcheado')
