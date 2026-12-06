import pathlib,re,numpy as np,json
from PIL import Image
root=pathlib.Path(__file__).resolve().parent.parent
src=(root/'design/motion.html').read_text(encoding='utf-8')
layout=[(m[0],*[int(v) for v in m[1:]]) for m in re.findall(r"\['(\w+)',(\d+),(\d+),(\d+),(\d+),'\w*'\]",src)]
frames=sorted((root/'work/motion-frames').glob('*.png'))
previous=None;diffs=[]
for idx,p in enumerate(frames):
 a=np.asarray(Image.open(p).convert('L').resize((512,384)),dtype=np.float32)
 if previous is not None:diffs.append([float(np.abs(a[y//2:(y+h)//2,x//2:(x+w)//2]-previous[y//2:(y+h)//2,x//2:(x+w)//2]).mean()) for _,x,y,w,h in layout])
 previous=a
m=np.array(diffs);report=[]
for j,(name,*_) in enumerate(layout):
 c=m[:,j];sp=[]
 for i in range(240,len(c)-7):
  nb=np.concatenate([c[i-6:i],c[i+1:i+7]])
  if c[i]>2 and c[i]>4*np.median(nb)+.2:sp.append(i)
 report.append({'card':name,'large_spikes':sp,'maximum_frame_difference':round(float(c[240:].max()),3)})
(root/'design/motion-verification.json').write_text(json.dumps(report,indent=2))
print(json.dumps({'cards':len(layout),'frames':len(frames),'large_spikes':sum(len(r['large_spikes']) for r in report)}),flush=True)
