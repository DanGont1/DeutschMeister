"""Local Windows exam speech worker. UTF-8 input files avoid Windows console code-page errors."""
from pathlib import Path
import sys, os, runpy, wave, site as site_module
ROOT = Path(__file__).resolve().parent
for stream in (sys.stdout,sys.stderr):
    if hasattr(stream,"reconfigure"):stream.reconfigure(encoding="utf-8",errors="replace")

def init(family):
    site = ROOT / family / 'site'
    site_module.addsitedir(str(site))
    if str(site) in sys.path:sys.path.remove(str(site))
    sys.path.insert(0, str(site))
    # Windows embeddable Python does not inherit site-package DLL lookup paths.
    # Retain handles for the life of this worker.
    if os.name == 'nt':
        global DLLS
        DLLS = [os.add_dll_directory(str(d)) for d in [site, ROOT/'py',site/'sherpa_onnx/lib',site/'sherpa_onnx_core/lib',site/'ai_edge_litert'] if d.is_dir()]

def supertonic(speaker, text, output):
    import sherpa_onnx
    import numpy as np
    m=ROOT/'supertonic'/'model'
    def p(name):return str(m/name)
    config=sherpa_onnx.OfflineTtsConfig(model=sherpa_onnx.OfflineTtsModelConfig(
        supertonic=sherpa_onnx.OfflineTtsSupertonicModelConfig(
            duration_predictor=p('duration_predictor.int8.onnx'),text_encoder=p('text_encoder.int8.onnx'),
            vector_estimator=p('vector_estimator.int8.onnx'),vocoder=p('vocoder.int8.onnx'),
            tts_json=p('tts.json'),unicode_indexer=p('unicode_indexer.bin'),voice_style=p('voice.bin')),
        debug=False,num_threads=2,provider='cpu'))
    if not config.validate():raise RuntimeError('Invalid Supertonic configuration')
    tts=sherpa_onnx.OfflineTts(config)
    g=sherpa_onnx.GenerationConfig();g.sid=int(speaker);g.speed=1.0;g.num_steps=8;g.extra={'lang':'de'}
    audio=tts.generate(text,g)
    pcm=np.asarray(audio.samples,dtype=np.float32)
    if pcm.size<100 or not np.isfinite(pcm).all():raise RuntimeError('Empty or invalid TTS audio')
    with wave.open(str(output),'wb') as w:
        w.setparams((1,2,int(audio.sample_rate),0,'NONE','not compressed'));w.writeframes((np.clip(pcm,-1,1)*32767).astype('<i2').tobytes())

def scylla_command(args):
    sys.argv=['scyllasband',*map(str,args)]
    runpy.run_module('scyllasband',run_name='__main__')

def main():
    family=sys.argv[1];assert family in ('supertonic','scylla')
    init(family)
    if family=='scylla' and sys.argv[2]=='download':
        scylla_command(['download','--flavor','litert','--models-dir',ROOT/'scylla'/'models','--repo','spybyscript/scyllasband','--revision','v4-20261106-apple','--yes']);return
    _,_,speaker,input_path,output_path=sys.argv
    text=Path(input_path).read_text(encoding='utf-8');assert 0<len(text)<=5000
    if family=='supertonic':supertonic(speaker,text,output_path)
    else:scylla_command(['speak','--engine','python','--backend','litert','--bundle',ROOT/'scylla'/'models'/'litert','--voice',speaker,'--language','de','--threads','2','--file',input_path,'-o',output_path])

if __name__=='__main__':main()
