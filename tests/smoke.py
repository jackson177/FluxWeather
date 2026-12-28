import subprocess as sp, time, re, pathlib, xml.etree.ElementTree as ET
out = pathlib.Path("screens")
out.mkdir(exist_ok=True)
def adb(*args):
    return sp.check_output(["adb", *map(str,args)], timeout=60)
def dump():
    adb("shell","uiautomator","dump","/sdcard/window.xml")
    return ET.fromstring(adb("exec-out","cat","/sdcard/window.xml"))
def tap(name):
    node = next(n for n in dump().iter() if n.get("text")==name)
    x,y,a,b = map(int,re.findall(r"\d+",node.get("bounds")))
    adb("shell","input","tap",(x+a)//2,(y+b)//2)
    time.sleep(1)
adb("install","-g","app/build/outputs/apk/debug/app-debug.apk")
adb("shell","cmd","uimode","night","yes")
adb("shell","am","start","-W","-n","com.flux.weather.debug/com.flux.weather.MainActivity","--ez","demo","true")
time.sleep(4)
try:
    for tab, check in [("Today","Next 24 hours"),("Forecast","Daily"),("Radar","Clouds"),("Menu","Saved cities")]:
        if tab!="Today": tap(tab)
        (out/(tab+".png")).write_bytes(adb("exec-out","screencap","-p"))
        labels=[n.get("text") for n in dump().iter() if n.get("text")]
        print(tab,labels)
        assert check in labels
    tap("Light")
    tap("Today")
    tap("Wind")
    (out/"light.png").write_bytes(adb("exec-out","screencap","-p"))
finally:
    (out/"crashes.txt").write_bytes(adb("logcat","-b","crash","-d"))
