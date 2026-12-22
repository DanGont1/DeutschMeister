"""Reproducible, fail-closed Windows app-image assembly. No user-side installation."""
from pathlib import Path
import hashlib, json, os, shutil, subprocess, sys, tempfile, time, urllib.request, wave, struct, math, zipfile

PIPER = "2023.11.14-2"
VOICE_REV = "v1.0.0"
MLS_SPEAKERS = [0, 25, 50, 75, 100, 125]
FFMPEG_SHA = "d1406dea139dba8b99409d78222272fe25fe30cc5dad7e11c70874f45e4ed17f"
PIPER_SHA = "f3c58906402b24f3a96d92145f58acba6d86c9b5db896d207f78dc80811efcea"
VOICES = [
    ("thorsten", "high", "9df1c43c61149ef9b39e618e2b861fbe41e1fcea9390b2dac62e8761573ea4f1"),
    ("kerstin", "low", "d352a7641892cebf2903859af94e9ba81a141110215fe3943bcda7f7da401b7a"),
]
TOOLS = Path(__file__).resolve().parent

def require(cond, msg):
    if not cond:
        raise RuntimeError(msg)

def digest(path):
    with path.open("rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()

def download(url, out, sha=None):
    out.parent.mkdir(parents=True, exist_ok=True)
    print("Downloading:", url, flush=True)
    for attempt in range(3):
        try:
            request = urllib.request.Request(url, headers={"User-Agent": "DeutschMeister-build/1"})
            with urllib.request.urlopen(request, timeout=120) as r, out.open("wb") as w:
                shutil.copyfileobj(r, w)
            require(out.stat().st_size > 0, f"Empty download: {url}")
            if sha:
                require(digest(out) == sha, f"SHA-256 mismatch: {url}")
            return
        except Exception as error:
            out.unlink(missing_ok=True)
            if attempt == 2:
                raise
            delay = 3 * (attempt + 1)
            if getattr(error, "code", None) == 429:
                retry = error.headers.get("Retry-After", "")
                delay = min(300, int(retry)) if retry.isdigit() else 65 * (attempt+1)
            print(f"Retrying download in {delay}s", flush=True)
            time.sleep(delay)

def run(args, **kw):
    return subprocess.run([str(x) for x in args], check=True, timeout=kw.pop("timeout", 1200), **kw)

def unzip(path, dest):
    with zipfile.ZipFile(path) as z:
        for i in z.infolist():
            p = dest / i.filename
            require(p.resolve().is_relative_to(dest.resolve()), "Unsafe zip entry")
        z.extractall(dest)

def extract_source_licenses(archive, licenses, name):
    """Recognize canonical top-level license files, including fmt's LICENSE.rst."""
    allowed = {"LICENSE", "LICENCE", "COPYING", "NOTICE", "COPYRIGHT"}
    extensions = {"", ".TXT", ".MD", ".RST", ".MARKDOWN"}
    with zipfile.ZipFile(archive) as z:
        candidates=[]
        primary=[]
        for info in z.infolist():
            parts=info.filename.split("/")
            if info.is_dir() or len(parts)!=2:
                continue
            filename=parts[-1]
            stem, ext=os.path.splitext(filename.upper())
            if stem in allowed and ext in extensions:
                candidates.append(info)
                if stem in {"LICENSE", "LICENCE", "COPYING"}:
                    primary.append(info)
        require(bool(primary), f"Source license missing for {name}")
        for info in candidates:
            data=z.read(info)
            require(bool(data.strip()), f"Empty license file for {name}: {info.filename}")
            (licenses/f"{name}-{Path(info.filename).name}").write_bytes(data)
        print(f"PASS: source notices for {name}: " + ", ".join(Path(i.filename).name for i in candidates), flush=True)

def wav_seconds(path):
    with wave.open(str(path), "rb") as f:
        return f.getnframes() / f.getframerate()

def smoke(root, tmp):
    exe = root / "ffmpeg" / "ffmpeg.exe"
    piper = root / "piper" / "piper.exe"
    env = dict(os.environ)
    env["PATH"] = str(Path(os.environ["SystemRoot"]) / "System32")
    license_text = run([exe, "-L"], env=env, capture_output=True, text=True).stdout
    require("Lesser General Public License" in license_text, "FFmpeg must be LGPL")
    src = tmp / "tone.wav"
    with wave.open(str(src), "wb") as f:
        f.setparams((1, 2, 16000, 0, "NONE", "not compressed"))
        f.writeframes(b"".join(struct.pack("<h", int(12000*math.sin(2*math.pi*440*i/16000))) for i in range(32000)))
    for speed in [0.5, 0.75, 1.25, 1.7, 2.0]:
        out = tmp / "tempo.wav"
        run([exe, "-nostdin", "-y", "-loglevel", "error", "-i", src, "-af", f"atempo={speed}", "-c:a", "pcm_s16le", out], env=env)
        require(abs(wav_seconds(out) - 2/speed) < .20, f"Bad duration at {speed}")
        with wave.open(str(out), "rb") as f:
            sr=f.getframerate(); vals=struct.unpack("<"+"h"*f.getnframes(), f.readframes(f.getnframes()))
        crossings=sum(a<=0<b for a,b in zip(vals, vals[1:]))
        require(abs(crossings/(len(vals)/sr)-440)<20, f"Pitch changed at {speed}")
    for name, quality, _ in VOICES:
        model = root / "voices" / f"de_DE-{name}-{quality}.onnx"
        for speaker in MLS_SPEAKERS if name == "mls" else [None]:
            out = tmp / f"{name}-{speaker}.wav"
            args = [piper, "--model", model, "--output_file", out, "--length_scale", "0.95", "--sentence_silence", "0.12"]
            if speaker is not None: args += ["--speaker", str(speaker)]
            run(args, cwd=piper.parent, env=env, input="Guten Morgen. Beh, Eh, Zeh. Null eins sieben sechs, zweiundvierzig, siebenundachtzig.\n".encode("utf-8"))
            require(wav_seconds(out) > .5, f"No speech from {name} speaker {speaker}")
            with wave.open(str(out), "rb") as f:
                require(f.getsampwidth() == 2, "Expected PCM16 speech")
                raw=f.readframes(f.getnframes()); vals=struct.unpack("<"+"h"*(len(raw)//2), raw)
                require(max(map(abs,vals))>120, "Silent voice output")
            print(f"PASS: {name} {speaker} offline speech")
    print("PASS: FFmpeg tempo/duration/pitch")

def find_msvc_crt():
    # Hosted runner images change Visual Studio versions. Discover installations
    # rather than assuming either a year-based path or a specific VC toolset.
    roots = [Path(os.environ[k]) for k in ("ProgramFiles", "ProgramFiles(x86)", "ProgramW6432") if os.environ.get(k)]
    installations = set()
    vswhere = next((p/"Microsoft Visual Studio"/"Installer"/"vswhere.exe" for p in roots
                    if (p/"Microsoft Visual Studio"/"Installer"/"vswhere.exe").is_file()), None)
    if vswhere is None and shutil.which("vswhere.exe"):
        vswhere = Path(shutil.which("vswhere.exe"))
    if vswhere:
        try:
            result = run([vswhere, "-all", "-prerelease", "-products", "*", "-format", "json", "-utf8"],
                         capture_output=True, encoding="utf-8-sig", timeout=30)
            installations.update(Path(i["installationPath"]) for i in json.loads(result.stdout)
                                 if i.get("installationPath"))
        except (OSError, ValueError, subprocess.SubprocessError) as exc:
            print("vswhere discovery failed, checking standard directories:", exc)
    for base in set(roots):
        vs = base/"Microsoft Visual Studio"
        for pattern in ("*/VC/Redist/MSVC", "*/*/VC/Redist/MSVC"):
            installations.update(p.parents[2] for p in vs.glob(pattern))
    candidates = set()
    for installation in installations:
        candidates.update((installation/"VC"/"Redist"/"MSVC").glob("*/x64/Microsoft.VC*.CRT"))
    required = ("msvcp140.dll", "vcruntime140.dll", "vcruntime140_1.dll")
    candidates = [p for p in candidates if all((p/dll).is_file() for dll in required)]
    require(bool(candidates), "MSVC x64 redistributable CRT not found in discovered Visual Studio installations: "
            + ", ".join(sorted(str(x) for x in installations)))
    def version(p):
        return tuple(int(c) if c.isdigit() else 0 for c in p.parents[1].name.split("."))
    chosen = max(candidates, key=lambda p: (version(p), str(p)))
    print("Using Microsoft x64 app-local redistributable:", chosen, flush=True)
    return chosen

POCKET_TAG = "v4.0.1"
POCKET_BINARY = "pocket-tts-3.3.0-x86_64-pc-windows-msvc.zip"
POCKET_SHA = "98753041f2e65744b989776f87bccb93f1f574a08afe1890c5427ec94cd6309c"
POCKET_MODEL_REV = "1e08e6a23401048648a9fdcfde2f89348215c2a7"
POCKET_TOKEN_REV = "4e1e0a3e611c51c0b4ed8174fc10f32a54644303"
POCKET_VOICE_REV = "a3055dcb533cf2ec90458008a01e7cef550bae2a"
POCKET_VOICES = ["juergen", "alba", "anna", "vera", "charles", "paul"]
def bundle_pocket(root, tmp, crt, exam_dest=None, validate=True):
    archive=tmp/POCKET_BINARY
    download(f"https://github.com/kyutai-labs/pocket-tts/releases/download/{POCKET_TAG}/{POCKET_BINARY}",archive,POCKET_SHA)
    unpack=tmp/"pocket-unpack";unpack.mkdir();unzip(archive,unpack)
    exes=list(unpack.rglob("pocket-tts.exe"));require(len(exes)==1,"Pocket executable missing")
    dest=exam_dest or root/"pocket";shutil.copytree(exes[0].parent,dest)
    for dll in crt.glob("*.dll"):shutil.copy2(dll,dest/dll.name)
    base="https://huggingface.co/kyutai/pocket-tts-without-voice-cloning/resolve/"
    download(base+POCKET_MODEL_REV+"/languages/german/model.safetensors",dest/"model.safetensors")
    download(base+POCKET_TOKEN_REV+"/languages/german/tokenizer.json",dest/"tokenizer.json")
    for voice in POCKET_VOICES:download(base+POCKET_VOICE_REV+f"/languages/german/embeddings/{voice}.safetensors",dest/f"{voice}.safetensors")
    config=dest/"german-local.yaml"
    download(f"https://raw.githubusercontent.com/kyutai-labs/pocket-tts/{POCKET_TAG}/pocket_tts/config/german.yaml",config)
    rows=config.read_text(encoding="utf-8").splitlines()
    replacements={"weights_path:":"model.safetensors","weights_path_without_voice_cloning:":"model.safetensors","tokenizer_path:":"tokenizer.json"}
    for i,line in enumerate(rows):
        for key,val in replacements.items():
            if line.lstrip().startswith(key):rows[i]=line[:len(line)-len(line.lstrip())]+key+" "+val
    config.write_text("\n".join(rows)+"\n",encoding="utf-8")
    require("hf://" not in config.read_text(encoding="utf-8"),"Pocket config must use local files only")
    download(f"https://raw.githubusercontent.com/kyutai-labs/pocket-tts/{POCKET_TAG}/LICENSE",root/"licenses/Pocket-TTS-LICENSE.txt")
    download(base+POCKET_MODEL_REV+"/README.md",root/"licenses/Pocket-TTS-MODEL-CARD.md")
    require("license: cc-by-4.0" in (root/"licenses/Pocket-TTS-MODEL-CARD.md").read_text(encoding="utf-8").lower(),"Unexpected Pocket model license")
    download("https://huggingface.co/kyutai/tts-voices/raw/main/README.md",root/"licenses/Pocket-TTS-VOICES.md")
    (root/"licenses/Pocket-TTS-ATTRIBUTION.txt").write_text("Pocket TTS by Kyutai (MIT software), German model and pretrained voice embeddings: https://huggingface.co/kyutai/pocket-tts-without-voice-cloning (CC BY 4.0). Voice sources: official German preset juergen; alba: Alba MacKenna CC BY 4.0; anna, vera, charles, paul: VCTK CC BY 4.0. See https://huggingface.co/kyutai/tts-voices and https://github.com/kyutai-labs/pocket-tts. Model weights unmodified, local YAML paths substituted. https://creativecommons.org/licenses/by/4.0/\n",encoding="utf-8")
    download("https://creativecommons.org/licenses/by/4.0/legalcode.txt",root/"licenses/Pocket-CC-BY-4.0.txt")
    env=dict(os.environ,HF_HUB_OFFLINE="1",HF_HOME=str(tmp/"empty-hf"));env.pop("HF_TOKEN",None)
    for voice in POCKET_VOICES if validate else []:
        out=tmp/f"pocket-{voice}.wav"
        run([dest/"pocket-tts.exe","generate","--config",config,"--voice",dest/f"{voice}.safetensors","--text","Guten Tag. Mein Name ist Becker. Beh, Eh, Zeh, Ka, Eh, Err. Null eins sieben sechs, vierundzwanzig, siebenundachtzig.","--output-path",out],cwd=dest,env=env,timeout=240)
        pcm=tmp/f"pocket-{voice}-pcm.wav"
        run([root/"ffmpeg/ffmpeg.exe","-nostdin","-y","-loglevel","error","-i",out,"-ac","1","-ar","24000","-c:a","pcm_s16le",pcm],env=env)
        require(1 < wav_seconds(pcm)<60,"Invalid Pocket speech: "+voice)
        with wave.open(str(pcm),"rb") as f:
            vals=struct.unpack("<"+"h"*f.getnframes(),f.readframes(f.getnframes()))
        require(max(abs(x) for x in vals)>500 and sum(x*x for x in vals)/len(vals)>1000,"Pocket speech silent: "+voice)
        print("PASS Pocket German voice:",voice,flush=True)

# Windows exam catalog: isolated runtimes and 30 candidates. A broken optional engine does not block the rest.
SUPER_TAG="v2.0.4"
SUPER_ARCHIVE="sherpa-onnx-supertonic-3-tts-int8-2026-05-11.tar.bz2"
SUPER_SHA="82fa96f91c4ef8abaae3a14a3f4153facf88bed821d1f7331cec2700f432c427"
SCYLLA_REV="0541ca64424cf8e30d6b539d440ef3675a262a28"
SCYLLA_NAMES="ariadne felix gwen ink kincade max orpheus poppy priya rex scylla stone thistle tuesday".split()
EXAM_DEMO="Guten Tag. Mein Name ist Becker. Beh, Eh, Zeh, Ka, Eh, Err. Meine Telefonnummer lautet: Null eins sieben sechs, vierundzwanzig, dreihundertfünfzehn, siebenundachtzig."

def portable_python(exam,tmp,crt):
    py=exam/'py';py.mkdir()
    archive=tmp/'python-3.12.10-embed-amd64.zip'
    download('https://www.python.org/ftp/python/3.12.10/python-3.12.10-embed-amd64.zip',archive)
    unzip(archive,py)
    for dll in crt.glob('*.dll'):shutil.copy2(dll,py/dll.name)
    require((py/'python.exe').is_file(), 'Portable Python missing')
    shutil.copy2(TOOLS/'exam_runner.py',exam/'runner.py')
    # The private Python distribution has an isolated sys.path; no global installation.
    return py/'python.exe'

def install_wheels(site,requirements):
    site.mkdir(parents=True,exist_ok=True)
    run([sys.executable,'-m','pip','install','--disable-pip-version-check','--no-compile','--only-binary=:all:',
         '--platform','win_amd64','--python-version','3.12','--implementation','cp','--abi','cp312','--target',site,*requirements],timeout=900)

def bundle_supertonic(exam,tmp,root):
    import tarfile
    d=exam/'supertonic';d.mkdir()
    install_wheels(d/'site',['sherpa-onnx==2.0.4','sherpa-onnx-core==2.0.4','numpy==2.2.6'])
    archive=tmp/SUPER_ARCHIVE
    download('https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/'+SUPER_ARCHIVE,archive,SUPER_SHA)
    unpack=tmp/'supertonic-unpack';unpack.mkdir()
    with tarfile.open(archive,'r:bz2') as z:
        for member in z.getmembers():
            require(member.isfile() or member.isdir(),'Unexpected model archive member')
            require((unpack/member.name).resolve().is_relative_to(unpack.resolve()),'Unsafe model archive')
        z.extractall(unpack,filter='data')
    files=list(unpack.rglob('voice.bin'));require(len(files)==1,'Supertonic voice style missing')
    shutil.copytree(files[0].parent,d/'model')
    download('https://huggingface.co/Supertone/supertonic-3/resolve/main/LICENSE',root/'licenses'/'Supertonic-OpenRAIL-M.txt')
    download('https://huggingface.co/Supertone/supertonic-3/resolve/main/README.md',root/'licenses'/'Supertonic-MODEL-CARD.md')
    download('https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/v2.0.4/LICENSE',root/'licenses'/'Sherpa-ONNX-LICENSE.txt')
    (root/'licenses'/'Supertonic-DISTRIBUTION.txt').write_text('Supertone Supertonic 3 model, INT8 sherpa-onnx conversion (upstream release). Use and redistribution subject to the included OpenRAIL-M license, especially paragraph 5 and Attachment A. The user must accept these terms before using the model. https://huggingface.co/Supertone/supertonic-3 and https://github.com/k2-fsa/sherpa-onnx\n',encoding='utf-8')

def bundle_scylla(exam,tmp,root,py):
    d=exam/'scylla';d.mkdir()
    install_wheels(d/'site',['numpy==2.2.6','ai-edge-litert==2.2.0','huggingface_hub>=0.23,<2'])
    archive=tmp/'scylla-source.zip';download(f'https://github.com/lowkeytea/scyllasband/archive/{SCYLLA_REV}.zip',archive)
    src=tmp/'scylla-unpack';src.mkdir();unzip(archive,src)
    dirs=list(src.glob('*/scyllasband'));require(len(dirs)==1,'Scylla source missing')
    shutil.copytree(dirs[0],d/'site'/'scyllasband')
    extract_source_licenses(archive,root/'licenses','ScyllasBand-runtime')
    download('https://huggingface.co/spybyscript/scyllasband/resolve/v4-20261106-apple/LICENSE',root/'licenses'/'ScyllasBand-MODEL-LICENSE.txt')
    download('https://huggingface.co/spybyscript/scyllasband/resolve/v4-20261106-apple/README.md',root/'licenses'/'ScyllasBand-MODEL-CARD.md')
    env=dict(os.environ,HF_HOME=str(tmp/'scylla-download-cache'),HF_HUB_DISABLE_TELEMETRY='1');env.pop('HF_HUB_OFFLINE',None);env.pop('HF_TOKEN',None)
    run([py,exam/'runner.py','scylla','download'],cwd=d,env=env,timeout=1800)
    require((d/'models/litert/manifest.json').is_file(),'Scylla model missing')
    # Remove example scores, not any model component.
    shutil.rmtree(d/'models/melodies',ignore_errors=True)
    (root/'licenses'/'ScyllasBand-ATTRIBUTION.txt').write_text('Scylla\'s Band by Spybyscript and lowkeytea; Apache 2.0 runtime and model. Unmodified v4-20261106-apple model bundle; source revision '+SCYLLA_REV+'\nhttps://huggingface.co/spybyscript/scyllasband\nhttps://github.com/lowkeytea/scyllasband\n',encoding='utf-8')

def bundle_exam_catalog(root,tmp,crt):
    exam=root/'exam';exam.mkdir();report=[];catalog=[]
    py=None
    try:py=portable_python(exam,tmp,crt)
    except Exception as exc:report.append('Portable Python: '+str(exc)[:280]);print('::warning::Portable Python unavailable:',exc)
    env=dict(os.environ,HF_HUB_OFFLINE='1',HF_HUB_DISABLE_TELEMETRY='1',HF_HOME=str(tmp/'empty-exam-hf'),PYTHONUTF8='1');env.pop('HF_TOKEN',None)
    textfile=tmp/'exam-demo.txt';textfile.write_text(EXAM_DEMO,encoding='utf-8')
    groups=[('supertonic',[(str(i),f'Supertonic 3 · Stimme {i+1:02d}') for i in range(10)]),
            ('scylla',[(v,'Scylla v4 · '+v.capitalize()) for v in SCYLLA_NAMES]),
            ('pocket',[(v,'Pocket DE · '+v.capitalize()) for v in POCKET_VOICES])]
    for family,voices in groups:
        d=exam/family
        try:
            if family=='supertonic':
                require(py is not None,'Portable Python fehlt');bundle_supertonic(exam,tmp,root)
            elif family=='scylla':
                require(py is not None,'Portable Python fehlt');bundle_scylla(exam,tmp,root,py)
            else:
                bundle_pocket(root,tmp,crt,exam_dest=d,validate=False)
        except Exception as exc:
            report.append(f'{family}: 0/{len(voices)} · {str(exc)[:260]}');print(f'::warning::{family} bundle failed: {exc}',flush=True);shutil.rmtree(d,ignore_errors=True);continue
        demo=d/'demo';demo.mkdir();n=0
        for speaker,label in voices:
            raw=tmp/f'{family}-{speaker}-raw.wav';out=demo/f'{speaker}.wav'
            try:
                if family=='pocket':args=[d/'pocket-tts.exe','generate','--config',d/'german-local.yaml','--voice',d/f'{speaker}.safetensors','--text',EXAM_DEMO,'--output-path',raw]
                else:args=[py,exam/'runner.py',family,speaker,textfile,raw]
                run(args,cwd=d,env=env,timeout=240)
                run([root/'ffmpeg/ffmpeg.exe','-nostdin','-y','-loglevel','error','-i',raw,'-ac','1','-ar','24000','-c:a','pcm_s16le',out],timeout=90,env=env)
                with wave.open(str(out),'rb') as w:
                    require(w.getsampwidth()==2 and w.getnchannels()==1 and 2<w.getnframes()/w.getframerate()<90,'Invalid demo duration / format')
                    vals=struct.unpack('<'+'h'*w.getnframes(),w.readframes(w.getnframes()));require(max(map(abs,vals))>500 and sum(x*x for x in vals)/len(vals)>1000,'Silent demo')
                catalog.append('\t'.join([family,speaker,label]));n+=1;print('PASS exam voice:',label,flush=True)
            except Exception as exc:
                out.unlink(missing_ok=True);report.append(f'{label}: fehlgeschlagen · {str(exc)[:160]}');print(f'::warning::Exam voice failed {label}: {exc}',flush=True)
                if family=='pocket':(d/f'{speaker}.safetensors').unlink(missing_ok=True)
            finally:raw.unlink(missing_ok=True)
        report.append(f'{family}: {n}/{len(voices)} technisch geprüft');
        if not n:shutil.rmtree(d,ignore_errors=True)
    require(len(catalog)>0,'No new exam voice passed; refusing an empty voice catalog')
    if not any(row.startswith(('supertonic\t','scylla\t')) for row in catalog):
        require(False,'Neither Supertonic nor Scylla passed; refusing to publish only previously tested Pocket voices')
    (exam/'catalog.tsv').write_text('\n'.join(catalog)+'\n',encoding='utf-8')
    (exam/'validation.txt').write_text(f'{len(catalog)}/30 Stimmen · technisch geprüfte Audiodateien, Aussprache nicht garantiert.\n'+'\n'.join(report)+'\n',encoding='utf-8')
    print((exam/'validation.txt').read_text(encoding='utf-8'),flush=True)
    summary=os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary,"a",encoding="utf-8") as f:f.write("\n### Windows Prüfungsstimmen\n\n"+(exam/"validation.txt").read_text(encoding="utf-8")+"\n")
    # Runtime package notices are retained even after deleting the shared model directories.
    for f in ('supertonic','scylla'):
        for p in (exam/f/'site').glob('*.dist-info'):
            for name in ('LICENSE','LICENSE.txt','NOTICE','NOTICE.txt','COPYING'):
                if (p/name).is_file():shutil.copy2(p/name,root/'licenses'/f'{p.name}-{name}')
    return len(catalog)

def verify_application_classes(image):
    # Inspect JVM references, not translated button labels. Compose can put
    # callbacks in separate classes, so check the whole Kotlin file family.
    package = "com/deutschmeister/desktop/"
    required = {
        "GroqCredential.class", "ExamVoiceCatalog.class", "VoiceRotation.class",
        "Listening.class", "VoiceSelectionKt.class", "TrainingPanelKt.class",
    }
    references = {
        "TrainingPanelKt": {b"GermanVoicePicker", b"VoiceSelectionKt"},
        "VoiceSelectionKt": {b"GermanVoicePicker", b"ExamVoiceCatalog", b"savePool", b"hide"},
        "JournalPanel": {b"GESAMTTEXT"},
    }
    for jar in (image / "app").rglob("*.jar"):
        with zipfile.ZipFile(jar) as z:
            for name in z.namelist():
                if not name.startswith(package) or not name.endswith(".class"):
                    continue
                local = name[len(package):]
                required.discard(local)
                for prefix, missing in references.items():
                    if missing and local.startswith(prefix):
                        data = z.read(name)
                        missing.difference_update([token for token in missing if token in data])
    failures = sorted(required)
    for prefix, missing in references.items():
        failures.extend(f"{prefix} -> {token.decode()}" for token in sorted(missing))
    require(not failures, "Missing Windows application components: " + ", ".join(failures))


def verify_application(image,tmp):
    verify_application_classes(image)
    test=TOOLS.parent.parent/"tests/WindowsCredentialSmoke.java"
    require(test.is_file(),"Missing DPAPI test")
    java=Path(os.environ["JAVA_HOME"])/"bin/java.exe"
    args=[java,"-cp",str(image/"app"/"*"),test]
    for mode in ["save","load","remove"]:run(args+[mode,tmp/"dpapi-test"],timeout=60)
    print("PASS Windows package marker and DPAPI across independent processes",flush=True)
    exam=TOOLS.parent.parent/"tests/WindowsExamVoiceSmoke.java"
    env=dict(os.environ,LOCALAPPDATA=str(tmp/"exam-voice-fixture"))
    run([java,"-cp",str(image/"app"/"*"),exam,tmp/"exam-voice-input"],env=env,timeout=120)

def main(image):
    require(os.name == "nt", "Windows runner required")
    require((image/"DeutschMeister.exe").is_file(), "App image not generated")
    crt = find_msvc_crt()
    target = image / "audio-tools"
    with tempfile.TemporaryDirectory(prefix="dm-audio-") as directory:
        tmp = Path(directory)
        root = tmp / "audio-tools"; root.mkdir()
        sources = root / "sources"; sources.mkdir()
        licenses = root / "licenses"; licenses.mkdir()
        ffdir = root / "ffmpeg"; ffdir.mkdir()
        archive = tmp/"piper.zip"
        download(f"https://github.com/rhasspy/piper/releases/download/{PIPER}/piper_windows_amd64.zip", archive, PIPER_SHA)
        unpack = tmp/"piper-unpack"; unpack.mkdir(); unzip(archive, unpack)
        exes = list(unpack.rglob("piper.exe")); require(len(exes)==1, "Invalid Piper package")
        shutil.copytree(exes[0].parent, root/"piper")
        require((root/"piper"/"espeak-ng-data").is_dir(),"Piper phoneme data missing")
        # Include the MSVC app-local redistributable files from the licensed build tools.
        for dll in crt.glob("*.dll"):
            shutil.copy2(dll, root/"piper"/dll.name)
        # Some native builds use the OpenMP redistributable from the same toolset.
        for omp in crt.parent.glob("Microsoft.VC*.OpenMP"):
            for dll in omp.glob("*.dll"):
                shutil.copy2(dll, root/"piper"/dll.name)
        # Corresponding source archives and upstream notices. The GPL component is
        # eSpeak NG; its exact fork revision is the one used for this Piper release.
        source_urls = {
          "piper": f"https://github.com/rhasspy/piper/archive/refs/tags/{PIPER}.zip",
          "piper-phonemize": f"https://github.com/rhasspy/piper-phonemize/archive/refs/tags/{PIPER}.zip",
          "espeak-ng": "https://github.com/rhasspy/espeak-ng/archive/0f65aa301e0d6bae5e172cc74197d32a6182200f.zip",
          "fmt": "https://github.com/fmtlib/fmt/archive/refs/tags/10.0.0.zip",
          "spdlog": "https://github.com/gabime/spdlog/archive/refs/tags/v1.12.0.zip",
        }
        for name,url in source_urls.items():
            dest=sources/f"{name}.zip"; download(url,dest)
            extract_source_licenses(dest, licenses, name)
        for filename in ["LICENSE","ThirdPartyNotices.txt"]:
            download(f"https://raw.githubusercontent.com/microsoft/onnxruntime/v1.14.1/{filename}", licenses/f"ONNXRuntime-{filename}")
        (licenses/"THIRD-PARTY-NOTICES.txt").write_text(
            "FFmpeg 7.1.6, LGPL-2.1-or-later; source and exact build script in sources/. https://ffmpeg.org/\n"
            "Piper 2023.11.14-2, MIT; includes eSpeak NG, GPL-3.0-or-later, and piper-phonemize. Source and licenses included.\n"
            "ONNX Runtime 1.14.1, MIT: https://github.com/microsoft/onnxruntime/tree/v1.14.1\n"
            "fmt 10.0.0 and spdlog 1.12.0 (MIT), licenses and source included.\n"
            "Microsoft Visual C++ app-local runtime: Microsoft redistributable files from Visual Studio build tools; Microsoft terms apply. https://learn.microsoft.com/cpp/windows/redistributing-visual-cpp-files\n"
            "Piper voices: MIT repository; Thorsten and Kerstin training datasets CC0; model cards bundled. Unmodified upstream models. https://huggingface.co/rhasspy/piper-voices\n",
            encoding="utf-8")
        base = f"https://huggingface.co/rhasspy/piper-voices/resolve/{VOICE_REV}/"
        download(base+"README.md", licenses/"piper-voices-README.md")
        require("license: mit" in (licenses/"piper-voices-README.md").read_text(encoding="utf-8"), "Unexpected voice repository license")
        for name, quality, sha in VOICES:
            key=f"de_DE-{name}-{quality}"; prefix=f"de/de_DE/{name}/{quality}/"
            download(base+prefix+key+".onnx", root/"voices"/(key+".onnx"), sha)
            config=root/"voices"/(key+".onnx.json")
            download(base+prefix+key+".onnx.json", config)
            json.loads(config.read_text(encoding="utf-8"))
            card=licenses/f"{key}-MODEL_CARD.txt"
            download(base+prefix+"MODEL_CARD",card)
            notice=card.read_text(encoding="utf-8")
            if name == "mls":
                require("CC-BY 4.0" in notice, f"Unexpected MLS dataset license: {key}")
                cfg=json.loads(config.read_text(encoding="utf-8"))
                require(cfg["num_speakers"] > max(MLS_SPEAKERS), "MLS speaker configuration invalid")
                download("https://creativecommons.org/licenses/by/4.0/legalcode.txt",licenses/"MLS-CC-BY-4.0.txt")
            else: require("CC0" in notice, f"Unexpected model license: {key}")
        # Validate all download URLs and notices before spending time building FFmpeg.
        src = tmp / "ffmpeg-7.1.6.tar.xz"
        download("https://ffmpeg.org/releases/ffmpeg-7.1.6.tar.xz", src, FFMPEG_SHA)
        msys = Path(os.environ.get("DM_MSYS2_ROOT", r"C:\msys64")) / "usr/bin/bash.exe"
        require(msys.is_file(), "MSYS2 missing on build runner")
        env = dict(os.environ, MSYSTEM="UCRT64", CHERE_INVOKING="1")
        # bash receives native Windows paths as positional parameters.
        run([msys,"-lc",'bash "$(cygpath -u "$1")" "$2"',"dm",TOOLS/"build-ffmpeg.sh",tmp], env=env, timeout=1800)
        ffsource = tmp / "ffmpeg-7.1.6"
        shutil.copy2(ffsource/"ffmpeg.exe", ffdir/"ffmpeg.exe")
        shutil.copy2(src, sources/src.name)
        shutil.copy2(TOOLS/"build-ffmpeg.sh", sources/"build-ffmpeg.sh")
        for filename in ["COPYING.LGPLv2.1","COPYING.LGPLv3","LICENSE.md"]:
            shutil.copy2(ffsource/filename, licenses/f"FFmpeg-{filename}")
        verify_application(image,tmp)
        smoke(root,tmp)
        bundle_exam_catalog(root,tmp,crt)
        manifest={p.relative_to(root).as_posix():digest(p) for p in sorted(root.rglob("*")) if p.is_file()}
        (root/"sha256-manifest.json").write_text(json.dumps(manifest,indent=2),encoding="utf-8")
        if target.exists(): shutil.rmtree(target)
        shutil.copytree(root,target)
        java=Path(os.environ["JAVA_HOME"])/"bin/java.exe"
        run([java,"-cp",str(image/"app"/"*"),TOOLS.parent.parent/"tests/WindowsLessonVoiceSmoke.java"],timeout=600)
    print("Windows audio tools, voices, notices and sources packaged:", target)

if __name__ == "__main__":
    main(Path(sys.argv[1]).resolve())
