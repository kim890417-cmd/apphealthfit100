from pathlib import Path
import os,shutil,subprocess,json,hashlib,zipfile,re
r=Path(r"C:/Users/sadase/Desktop/app만들기/건강어플")
e=json.loads(Path(r"C:/Users/sadase/Desktop/app만들기/갓생투두/_작업자료/1.6/build-environment.json").read_text('utf8'))
os.environ.update(JAVA_HOME=e['java'],ANDROID_HOME=e['sdk'],ANDROID_SDK_ROOT=e['sdk']);os.environ['PATH']=str(Path(e['java'])/'bin')+os.pathsep+os.environ.get('PATH','')
files=['index.html','app.js','style.css','meal-core.js','meals.js','meals.css','meal-integration.css','note-brand.js','note-brand.css','lucide.min.js','lucide-LICENSE.txt','icon.png','food-catalog.html','food-catalog.css','food-catalog.js','food-search-worker.js']
files += [str(p.relative_to(r)).replace('\\','/') for p in (r/'food-data').glob('*.json')]
for dest in [r/'www',r/'android/app/src/main/assets/public']:
 dest.mkdir(parents=True,exist_ok=True)
 for f in files:
  (dest/f).parent.mkdir(parents=True,exist_ok=True);shutil.copy2(r/f,dest/f)
 (dest/'assets').mkdir(exist_ok=True);shutil.copy2(r/'assets/note-meal.webp',dest/'assets/note-meal.webp')
subprocess.run([str(r/'android/gradlew.bat'),'lintRelease','assembleRelease','bundleRelease','--no-daemon'],cwd=r/'android',check=True)
out=r/'출시/1.7';out.mkdir(parents=True,exist_ok=True)
aab=out/'건강노트-1.7-api36-release.aab';apk=out/'건강노트-1.7-테스트.apk'
shutil.copy2(r/'android/app/build/outputs/bundle/release/app-release.aab',aab);shutil.copy2(r/'android/app/build/outputs/apk/release/app-release.apk',apk)
jarsigner=Path(e['java'])/'bin/jarsigner.exe';v=subprocess.run([str(jarsigner),'-verify',str(aab)],capture_output=True,text=True);assert v.returncode==0 and 'jar verified' in v.stdout
keytool=Path(e['java'])/'bin/keytool.exe'
def certificate(p):
 out=subprocess.run([str(keytool),'-J-Duser.language=en','-printcert','-jarfile',str(p)],capture_output=True,text=True,check=True).stdout
 m=re.search(r'SHA256:\s*([A-F0-9:]+)',out);assert m;return m.group(1)
assert certificate(aab)==certificate(r/'건강노트-1.4-api36-release.aab'),'Release signing certificate changed'
apksigner=Path(e['sdk'])/'build-tools/36.0.0/apksigner.bat';subprocess.run([str(apksigner),'verify',str(apk)],check=True)
with zipfile.ZipFile(aab) as z:
 for f in files+['assets/note-meal.webp']:assert z.read('base/assets/public/'+f)==(r/f).read_bytes(),f
 assert not any('/작업백업/' in x or '/미리보기_' in x or x.endswith('.key') or '/settings/' in x or 'imagegen-prompt' in x for x in z.namelist())
 assert b'streak-badge' not in z.read('base/assets/public/index.html')
report={'version':'1.7','versionCode':8,'targetSdk':36,'compileSdk':36,'sameReleaseCertificate':True,'aabSignatureVerified':True,'apkSignatureVerified':True,'sourceAssetsMatch':True,'dayStreakBadgeRemoved':True,'physicalDeviceTest':False,'artifacts':[{'name':p.name,'bytes':p.stat().st_size,'sha256':hashlib.sha256(p.read_bytes()).hexdigest()} for p in [aab,apk]]}
(out/'빌드검증.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf8');print(json.dumps(report,ensure_ascii=False))
