import argparse,io,os,sys,json,time,pathlib,subprocess
from multiprocessing import Process
ROOT=pathlib.Path(__file__).resolve().parent.parent

OUT=ROOT/'design'
FRAMES=ROOT/'work'/'motion-frames'
CHROME=__import__('os').environ.get('SMS_CHROME')

def worker(w,workers,fps,seconds):
    from playwright.sync_api import sync_playwright
    from PIL import Image
    total=round(fps*seconds);a=w*total//workers;b=(w+1)*total//workers
    with sync_playwright() as p:
        browser=p.chromium.launch(executable_path=CHROME,headless=True,args=['--force-color-profile=srgb','--font-render-hinting=none'])
        page=browser.new_page(viewport={'width':1024,'height':768},device_scale_factor=2.8125)
        errors=[];page.on('pageerror',lambda e:errors.append(str(e)))
        page.goto((OUT/'motion.html').as_uri());page.evaluate('document.fonts.ready')
        for i in range(a,b):
            page.evaluate('(t)=>draw(t)',i/fps)
            raw=page.screenshot(timeout=30000)
            Image.open(io.BytesIO(raw)).convert('RGB').resize((1440,1080),Image.Resampling.LANCZOS).save(FRAMES/f'{i:05d}.png',compress_level=1)
            if (i-a+1)%120==0:print(f'Worker {w+1}: {i-a+1}/{b-a} frames',flush=True)
        browser.close()
        if errors:raise RuntimeError(errors)
    print(f'Worker {w+1} complete',flush=True)

def main():
    ap=argparse.ArgumentParser();ap.add_argument('--fps',type=int,default=120);ap.add_argument('--seconds',type=int,default=24);ap.add_argument('--workers',type=int,default=6);a=ap.parse_args()
    FRAMES.mkdir(parents=True,exist_ok=True)
    started=time.time()
    ps=[Process(target=worker,args=(i,a.workers,a.fps,a.seconds)) for i in range(a.workers)]
    [p.start() for p in ps];[p.join() for p in ps]
    if any(p.exitcode!=0 for p in ps):raise SystemExit('Frame render failed')
    expected=a.fps*a.seconds
    if not all((FRAMES/f'{i:05d}.png').exists() for i in range(expected)):raise SystemExit('Missing frames')
    common=['ffmpeg','-hide_banner','-loglevel','error','-y','-framerate',str(a.fps),'-i',str(FRAMES/'%05d.png'),'-frames:v',str(expected),'-an','-c:v','libx264','-preset','medium','-crf','18','-pix_fmt','yuv420p','-movflags','+faststart']
    subprocess.run(common+[str(OUT/'sms-list-motion-120fps.mp4')],check=True)
    subprocess.run(['ffmpeg','-hide_banner','-loglevel','error','-y','-i',str(OUT/'sms-list-motion-120fps.mp4'),'-vf','fps=60','-an','-c:v','libx264','-preset','medium','-crf','18','-pix_fmt','yuv420p','-movflags','+faststart',str(OUT/'sms-list-motion-60fps.mp4')],check=True)
    for name in ['sms-list-motion-120fps.mp4','sms-list-motion-60fps.mp4']:
        r=subprocess.run(['ffprobe','-v','error','-select_streams','v:0','-show_entries','stream=width,height,r_frame_rate,nb_frames,duration','-of','json',str(OUT/name)],capture_output=True,text=True,check=True)
        print(name,r.stdout,flush=True)
    print(f'Finished in {time.time()-started:.1f} seconds',flush=True)
if __name__=='__main__':main()
