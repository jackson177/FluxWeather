import os, subprocess as sp, time, re, pathlib, xml.etree.ElementTree as ET
out = pathlib.Path("screens")
out.mkdir(exist_ok=True)
def adb(*args):
    return sp.check_output(["adb", *map(str,args)], timeout=60)
def dump():
    adb("shell","uiautomator","dump","/sdcard/window.xml")
    return ET.fromstring(adb("exec-out","cat","/sdcard/window.xml"))
def tap(name):
    node = next(n for n in dump().iter() if n.get("text")==name or n.get("content-desc")==name)
    x,y,a,b = map(int,re.findall(r"\d+",node.get("bounds")))
    adb("shell","input","tap",(x+a)//2,(y+b)//2)
    time.sleep(1)
# The CI runner shares memory between the Android emulator and the release build.
if os.environ.get("GITHUB_ACTIONS"):
    sp.run(["./gradlew","--stop"],check=True,timeout=90)
    boot_log=sp.Popen(["adb","logcat","-v","brief","-s","AndroidRuntime","ActivityManager","ActivityTaskManager","OpenGLRenderer","libc","DEBUG","HWUI","SurfaceFlinger","am_crash","lmkd"],stdout=(out/"boot.txt").open("wb"),stderr=sp.STDOUT)
    print(adb("shell","wm","size"),flush=True)
    print("Runner free disk",__import__("shutil").disk_usage("."),flush=True)
print(adb("install","-g","app/build/outputs/apk/debug/app-debug.apk"),flush=True)
adb("shell","cmd","uimode","night","yes")
print(adb("shell","am","start","-W","-n","com.flux.weather.debug/com.flux.weather.MainActivity","--ez","demo","true"),flush=True)
time.sleep(4)
try:
    import struct
    (out/"first.png").write_bytes(adb("exec-out","screencap","-p"))
    width,height=struct.unpack(">II",(out/"first.png").read_bytes()[16:24])
    adb("shell","input","swipe",width//2,int(height*.32),width//2,int(height*.82),650)
    time.sleep(.35)
    (out/"refresh.png").write_bytes(adb("exec-out","screencap","-p"))
    assert any("Refreshing weather" in n.get("content-desc","") for n in dump().iter())
    time.sleep(2.5)
    tap("Profile")
    assert any(n.get("text")=="Choose photo" for n in dump().iter())
    (out/"profile.png").write_bytes(adb("exec-out","screencap","-p"))
    adb("shell","input","keyevent","KEYCODE_BACK")
    time.sleep(.6)
    for tab, check in [("Today","Next 24 hours"),("Forecast","Daily"),("Radar","Clouds"),("Menu","Saved cities")]:
        if tab!="Today": tap(tab)
        (out/(tab+".png")).write_bytes(adb("exec-out","screencap","-p"))
        labels=[n.get("text") for n in dump().iter() if n.get("text")]
        print(tab,labels)
        assert check in labels
        if tab=="Today":
            assert labels.index("Baghdad · 22°") < labels.index("22°")
        if tab=="Radar":
            tap("Wind")
            (out/"wind.png").write_bytes(adb("exec-out","screencap","-p"))
            assert any("Wind" == n.get("text","") for n in dump().iter())
            tap("Clouds")
            (out/"clouds.png").write_bytes(adb("exec-out","screencap","-p"))
            adb("shell","input","tap",int(width*.37),int(height*.52))
            time.sleep(1)
            assert any(n.get("text","").startswith("Pin ·") for n in dump().iter())
            (out/"pin.png").write_bytes(adb("exec-out","screencap","-p"))
    if not any(n.get("text")=="Light" for n in dump().iter()):
        adb("shell","input","swipe",width//2,int(height*.74),width//2,int(height*.41),650)
        time.sleep(1)
    tap("Light")
    tap("Today")

    def verify_city(city):
        labels=[n.get("text") for n in dump().iter() if n.get("text")]
        print("Checking selected city",city,labels)
        assert any(t.startswith(city+" · ") for t in labels)
    verify_city("Baghdad")
    y=int(height*.53)
    preview = next(n for n in dump().iter() if "Use city Erbil" in n.get("content-desc",""))
    left,top,right,bottom=map(int,re.findall(r"\d+",preview.get("bounds")))
    assert abs((right-left)/(bottom-top)-58/222)<.02, preview.attrib
    (out/"preview.png").write_bytes(adb("exec-out","screencap","-p"))
    adb("shell","input","swipe",int(width*.68),y,int(width*.12),y,420)
    time.sleep(1)
    verify_city("Baghdad")
    adb("shell","input","tap",width//3,y)
    time.sleep(1)
    verify_city("Erbil")
    # Another swipe at the end must keep the Erbil card in front.
    adb("shell","input","swipe",int(width*.68),y,int(width*.12),y,420)
    time.sleep(1)
    adb("shell","input","tap",width//3,y)
    time.sleep(1)
    verify_city("Erbil")
    (out/"light.png").write_bytes(adb("exec-out","screencap","-p"))
    def city_button():
        node = next(n for n in dump().iter() if "New city" in n.get("content-desc",""))
        x,y,a,b = map(int,re.findall(r"\d+",node.get("bounds")))
        return x,y,a,b
    x,y,a,b = city_button()
    assert a-x > (b-y)*1.5, (x,y,a,b)
    adb("shell","input","swipe",width//3,int(height*.76),width//3,int(height*.34),700)
    time.sleep(.6)
    x,y,a,b = city_button()
    assert abs((a-x)-(b-y)) < 5, (x,y,a,b)
    (out/"compact.png").write_bytes(adb("exec-out","screencap","-p"))
    adb("shell","input","swipe",width//3,int(height*.43),width//3,int(height*.52),450)
    time.sleep(.5)
    x,y,a,b = city_button()
    assert a-x > (b-y)*1.5, (x,y,a,b)
    adb("shell","input","tap",(x+a)//2,(y+b)//2)
    time.sleep(1)
    assert any(n.get("text")=="Add a city" for n in dump().iter())
    adb("shell","input","keyevent","KEYCODE_BACK")
    time.sleep(1)
    for _ in range(6):
        labels=[n.get("text") for n in dump().iter()]
        if "Sunrise" in labels and "Sunset" in labels:
            break
        adb("shell","input","swipe",width//2,int(height*.75),width//2,int(height*.5),650)
        time.sleep(.8)
    assert "Sunrise" in labels and "Sunset" in labels, labels
    (out/"conditions.png").write_bytes(adb("exec-out","screencap","-p"))
    adb("shell","cmd","uimode","night","yes")
    adb("shell","am","start","-W","-n","com.flux.weather.debug/com.flux.weather.WidgetCheck")
    time.sleep(3)
    tree = dump()
    widgets = [n.get("content-desc","") for n in tree.iter() if "weather_tile" in n.get("resource-id","")]
    native = [n.get("text") for n in tree.iter() if n.get("class")=="android.widget.TextView"]
    (out/"widgets.png").write_bytes(adb("exec-out","screencap","-p"))
    assert "7°" in native and "Baghdad" in native, native
    assert len(widgets)==4 and any("7°" in d for d in widgets), widgets
    adb("shell","cmd","statusbar","expand-notifications")
    time.sleep(1)
    (out/"shade.png").write_bytes(adb("exec-out","screencap","-p"))
    adb("shell","cmd","statusbar","collapse")
    time.sleep(.6)
    # Capture production map behavior separately. External data availability varies.
    adb("shell","am","force-stop","com.flux.weather.debug")
    adb("shell","am","start","-W","-n","com.flux.weather.debug/com.flux.weather.MainActivity")
    time.sleep(6)
    if any(n.get("text")=="Not now" for n in dump().iter()): tap("Not now")
    tap("Radar")
    time.sleep(9)
    (out/"live-radar.png").write_bytes(adb("exec-out","screencap","-p"))
    print("Live radar",[n.get("text") for n in dump().iter() if n.get("text")])
    if any(n.get("text")=="✓ Rain chance" for n in dump().iter()):
        (out/"live-chance.png").write_bytes(adb("exec-out","screencap","-p"))
        tap("Radar history")
        time.sleep(4)
        (out/"history.png").write_bytes(adb("exec-out","screencap","-p"))
    elif any(n.get("text")=="Rain chance" for n in dump().iter()):
        tap("Rain chance")
        time.sleep(6)
        (out/"live-chance.png").write_bytes(adb("exec-out","screencap","-p"))
finally:
    if os.environ.get("GITHUB_ACTIONS"): boot_log.terminate()
    (out/"crashes.txt").write_bytes(adb("logcat","-b","crash","-d"))
