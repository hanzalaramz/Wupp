"""Downloads the files listed in TranscriptCatalog.kt into a folder, the way the app does, for CI."""
import concurrent.futures
import gzip
import hashlib
import pathlib
import re
import sys
import urllib.request

CATALOG = "app/src/main/java/com/wa/beastclient/data/media/TranscriptCatalog.kt"
# President Kennedy's 1961 inaugural address, public domain.
SPEECH = "https://raw.githubusercontent.com/ggml-org/whisper.cpp/v1.7.4/samples/jfk.wav"

out = pathlib.Path(sys.argv[1])
out.mkdir(parents=True, exist_ok=True)
source = pathlib.Path(CATALOG).read_text(encoding="utf-8")
base = "".join(re.search(r'"(https://huggingface\.co/[^"]+)" \+\s*"([0-9a-f]{40}/models/)', source).groups())
files = re.findall(r'TranscriptFile\("([^"]+)", ([\d_]+)L, "([0-9a-f]{64})"\)', source)
languages = re.findall(r'TranscriptLanguage\("([^"]+)", "[^"]+", "[^"]+", "([^"]+)"(?:, "([^"]+)")?\)', source)


def fetch(file):
    name, size, sha256 = file
    for attempt in range(3):
        try:
            data = urllib.request.urlopen(f"{base}{name}.gz", timeout=60).read()
            break
        except OSError:
            if attempt == 2:
                raise
    assert len(data) == int(size.replace("_", "")), f"{name}: {len(data)} bytes"
    assert hashlib.sha256(data).hexdigest() == sha256, f"{name}: wrong checksum"
    (out / name).write_bytes(gzip.decompress(data))
    return name


with concurrent.futures.ThreadPoolExecutor(6) as pool:
    for done in pool.map(fetch, files):
        print("ok", done)
(out / "speech.wav").write_bytes(urllib.request.urlopen(SPEECH, timeout=60).read())
rows = [
    "\t".join((model, model_code or code, code if code.startswith("ku-") else code.split("-")[0]))
    for code, model, model_code in languages
]
(out / "languages.tsv").write_text("\n".join(rows), encoding="utf-8")
print(len(files), "files,", len(rows), "languages")
