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
    # Use a phone-sized profile at 2x density to check artwork and native text.
    adb("shell","wm","size","720x1520")
    adb("shell","wm","density","320")
    time.sleep(2)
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
    tap("Compare cities")
    assert any(n.get("text")=="Erbil" for n in dump().iter())
    tap("Rain")
    assert any(n.get("text")=="Peak precipitation chance" for n in dump().iter())
    assert any(n.get("text")=="Refresh all" for n in dump().iter())
    (out/"compare.png").write_bytes(adb("exec-out","screencap","-p"))
    tap("Wind")
    assert any(n.get("text")=="Strongest wind" for n in dump().iter())
    tap("Close")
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
        if tab=="Forecast":
            tap("Rain")
            assert any("Peak chance" in n.get("text","") for n in dump().iter())
            (out/"rain-days.png").write_bytes(adb("exec-out","screencap","-p"))
            tap("Daily")
            tap("Open day")
            assert any(n.get("text")=="Temperature" for n in dump().iter())
            (out/"day.png").write_bytes(adb("exec-out","screencap","-p"))
            tap("Next day")
            tap("Wind")
            assert any(n.get("text")=="Wind speed" for n in dump().iter())
            (out/"tomorrow.png").write_bytes(adb("exec-out","screencap","-p"))
            adb("shell","input","swipe",width//2,int(height*.82),width//2,int(height*.26),650)
            time.sleep(1)
            (out/"metrics.png").write_bytes(adb("exec-out","screencap","-p"))
            tap("Close forecast")
            tap("Compact cards")
            assert any(n.get("content-desc")=="Show rich cards" for n in dump().iter())
            (out/"dense.png").write_bytes(adb("exec-out","screencap","-p"))
            tap("Show rich cards")
            for i in range(5):
                adb("shell","input","swipe",width//2,int(height*.78),width//2,int(height*.30),600)
                time.sleep(.7)
                if i in (0,4):
                    (out/("stack-top.png" if i==0 else "stack-end.png")).write_bytes(adb("exec-out","screencap","-p"))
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
            tap("Point forecast")
            assert any(n.get("text")=="Pinned forecast" for n in dump().iter())
            tap("Humidity")
            (out/"point.png").write_bytes(adb("exec-out","screencap","-p"))
            tap("Close point forecast")
            tap("Map layers")
            (out/"options.png").write_bytes(adb("exec-out","screencap","-p"))
            tap("Precipitation")
            tap("Done")
            assert any(n.get("text")=="Precipitation" for n in dump().iter())
            (out/"amount.png").write_bytes(adb("exec-out","screencap","-p"))
            adb("shell","input","swipe",5,int(height*.78),5,int(height*.42),650)
            time.sleep(1)
            (out/"area.png").write_bytes(adb("exec-out","screencap","-p"))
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
    for _ in range(10):
        labels=[n.get("text") for n in dump().iter()]
        if "Sunrise" in labels and "Sunset" in labels:
            break
        # Stay in the page gutter so the map and hourly strip cannot consume the drag.
        x=max(3,int(width*.025))
        adb("shell","input","swipe",x,int(height*.72),x,int(height*.44),650)
        time.sleep(.8)
    assert "Sunrise" in labels and "Sunset" in labels, labels
    (out/"conditions.png").write_bytes(adb("exec-out","screencap","-p"))
    def reveal(title):
        for _ in range(14):
            node=next((n for n in dump().iter() if n.get("text")==title),None)
            if node is not None:
                x,y,a,b=map(int,re.findall(r"\d+",node.get("bounds")))
                if height*.16 < y < height*.64:
                    return
            adb("shell","input","swipe",int(width*.025),int(height*.70),int(width*.025),int(height*.43),650)
            time.sleep(.6)
        raise AssertionError(title)
    reveal("UV index")
    (out/"cards.png").write_bytes(adb("exec-out","screencap","-p"))
    tap("UV index")
    (out/"uv.png").write_bytes(adb("exec-out","screencap","-p"))
    tap("7 days")
    assert any(n.get("text")=="Daily peak" for n in dump().iter())
    (out/"week.png").write_bytes(adb("exec-out","screencap","-p"))
    tap("Close details")
    reveal("Air quality")
    (out/"air.png").write_bytes(adb("exec-out","screencap","-p"))
    reveal("Outdoor planner")
    tap("Cycle")
    (out/"plan.png").write_bytes(adb("exec-out","screencap","-p"))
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
    (out/"crashes.txt").write_bytes(adb("logcat","-b","crash","-d"))
