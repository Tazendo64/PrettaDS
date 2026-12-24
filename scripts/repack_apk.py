#!/usr/bin/env python3
"""Reconstruye un APK conservando entradas/orden/comprimidos originales, reemplazando
classes.dex y aplicando alineacion de 4 bytes a entradas STORED (zipalign -p 4)."""
import sys, zipfile, struct, zlib

src, dex, out = sys.argv[1], sys.argv[2], sys.argv[3]
repl = {'classes.dex': open(dex, 'rb').read()}
for arg in sys.argv[4:]:
    name, path = arg.split('=', 1)
    repl[name] = open(path, 'rb').read()
zin = zipfile.ZipFile(src, 'r')
raw = open(src, 'rb').read()

entries = []  # (name, info, header_offset, comp_bytes, crc, file_size)

for info in zin.infolist():
    name = info.filename
    upper = name.upper()
    if upper.endswith(('.SF', '.RSA', '.DSA', '.EC')) or upper == 'META-INF/MANIFEST.MF':
        continue
    h = info.header_offset
    assert raw[h:h+4] == b'PK\x03\x04', name
    n, ex = struct.unpack_from('<HH', raw, h + 26)
    local_extra = raw[h + 30 + n:h + 30 + n + ex]
    data_off = h + 30 + n + ex
    if name in repl:
        assert info.compress_type == zipfile.ZIP_DEFLATED, name
        data = repl[name]
        co = zlib.compressobj(9, zlib.DEFLATED, -15)
        comp = co.compress(data) + co.flush()
        crc = zlib.crc32(data) & 0xffffffff
        fsize = len(data)
    else:
        comp = raw[data_off:data_off + info.compress_size]
        crc = info.CRC
        fsize = info.file_size
    entries.append((name, info, comp, crc, fsize, local_extra))

with open(out, 'wb') as f:
    offsets = []
    for name, info, comp, crc, fsize, local_extra_orig in entries:
        fname = name.encode('utf-8')
        flags = info.flag_bits & ~0x08
        method = info.compress_type
        dt = info.date_time
        dostime = (dt[3] << 11) | (dt[4] << 5) | (dt[5] // 2)
        dosdate = ((dt[0] - 1980) << 9) | (dt[1] << 5) | dt[2]
        pad = 0
        cur = f.tell()
        if method == zipfile.ZIP_STORED:
            pad = -(cur + 30 + len(fname) + len(local_extra_orig)) % 4
        local_extra = local_extra_orig + b'\x00' * pad
        offsets.append(cur)
        f.write(struct.pack('<4sHHHHHIIIHH', b'PK\x03\x04',
                            info.extract_version, flags, method,
                            dostime, dosdate, crc, len(comp), fsize,
                            len(fname), len(local_extra)))
        f.write(fname)
        f.write(local_extra)
        f.write(comp)
    cd_start = f.tell()
    for (name, info, comp, crc, fsize, local_extra_orig), off in zip(entries, offsets):
        fname = name.encode('utf-8')
        extra = info.extra
        dt = info.date_time
        dostime = (dt[3] << 11) | (dt[4] << 5) | (dt[5] // 2)
        dosdate = ((dt[0] - 1980) << 9) | (dt[1] << 5) | dt[2]
        f.write(struct.pack('<4sHHHHHHIIIHHHHHII', b'PK\x01\x02',
                            info.create_version, info.extract_version,
                            info.flag_bits & ~0x08, info.compress_type,
                            dostime, dosdate, crc, len(comp), fsize,
                            len(fname), len(extra), len(info.comment),
                            0, info.internal_attr,
                            info.external_attr, off))
        f.write(fname)
        f.write(extra)
        f.write(info.comment)
    cd_end = f.tell()
    f.write(struct.pack('<4sHHHHIIH', b'PK\x05\x06', 0, 0,
                        len(entries), len(entries), cd_end - cd_start, cd_start, 0))

zin.close()
print('OK:', out, 'entradas:', len(entries))
