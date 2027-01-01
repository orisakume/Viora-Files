"""Build the debug-signed Viora Files APK on Windows."""
from pathlib import Path
import os, subprocess, tempfile, zipfile
os.chdir(Path(__file__).resolve().parent)
sdk=Path(os.getenv("ANDROID_HOME", Path(os.environ["LOCALAPPDATA"])/"Android/Sdk"))
bt=sdk/"build-tools/36.0.0"
jar=sdk/"platforms/android-35/android.jar"
java=Path(os.environ.setdefault("JAVA_HOME",r"C:\Program Files\Android\Android Studio\jbr"))
def run(*args):
    subprocess.run(list(map(str,args)),check=True)
apk=Path("Viora-Files-1.4.1.apk").resolve()
src=Path("app/src/main")
with tempfile.TemporaryDirectory() as tmp:
    t=Path(tmp)
    for f in [src/"AndroidManifest.xml",*src.rglob("*.java")]:
        text=f.read_text(encoding="utf8")

        (t/f.name).write_text(text,encoding="utf8")
    run(bt/"aapt2.exe","compile","--dir",src/"res","-o",t/"res.zip")
    run(bt/"aapt2.exe","link","-I",jar,"--manifest",t/"AndroidManifest.xml","--version-code",8,"--version-name","1.4.1","-o",t/"base.apk",t/"res.zip")
    run(java/"bin/javac.exe","--release",8,"-encoding","UTF-8","-cp",str(jar)+os.pathsep+"libs/pdfbox.jar","-d",t,*t.glob("*.java"))
    run(bt/"d8.bat","--lib",jar,"--min-api",29,"--output",t,"libs/pdfbox.jar",*t.rglob("*.class"))
    with zipfile.ZipFile(t/"base.apk","a") as z:z.write(t/"classes.dex","classes.dex",zipfile.ZIP_DEFLATED)
    with zipfile.ZipFile(t/"base.apk","a",zipfile.ZIP_DEFLATED) as z, zipfile.ZipFile("libs/pdfbox.aar") as lib:
        for n in lib.namelist():
            if n.startswith("assets/") and not n.endswith("/"):z.writestr(n,lib.read(n))
        for path in Path("libs").glob("*.txt"):z.write(path,"assets/licenses/"+path.name)
    run(bt/"zipalign.exe","-f",4,t/"base.apk",t/"aligned.apk")
    run(bt/"apksigner.bat","sign","--ks",Path.home()/".android/debug.keystore","--ks-pass","pass:android","--out",apk,t/"aligned.apk")
    run(bt/"apksigner.bat","verify","--verbose",apk)
