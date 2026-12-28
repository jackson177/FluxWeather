"""Import the pinned Hyla artwork into the Android assets directory."""
from pathlib import Path
import io, subprocess, zipfile
from xml.etree import ElementTree

ref = '77d1697cead6d4e3f24f265cb15ee9586a3f60b3'
root = Path(__file__).parent / 'src/main/assets/hyla'
icons = """clear_day clear_night mostly_clear_night partly_cloudy_day partly_cloudy_night
cloudy haze_fog drizzle heavy_rain rain_showers scattered_rain_showers_day
scattered_rain_showers_night flurries snow_showers heavy_snow scattered_snow_showers_day
scattered_snow_showers_night thunderstorms mixed_rain_hail_sleet""".split()

def fetch(url):
    return subprocess.check_output(['curl','--fail','--silent','--show-error','--retry','2',
                                    '--max-time','60','-L',url])

for version in ('v1','v0'):
    prefix = f'icons/weather/{version}'
    names = [f'{palette}/{icon}.svg' for palette in ('light','dark') for icon in icons
             if (icon=='mixed_rain_hail_sleet') == (version=='v0')]
    files = {}
    try:
        data = fetch(f'https://gitlab.com/api/v4/projects/51654218/repository/archive.zip?sha={ref}&path={prefix}')
        with zipfile.ZipFile(io.BytesIO(data)) as archive:
            for item in archive.namelist():
                if item.endswith('.svg'):
                    files['/'.join(item.split('/')[-2:])] = archive.read(item)
    except (zipfile.BadZipFile,subprocess.CalledProcessError):
        print('Archive unavailable, using individual artwork files')
    for name in names:
        data = files.get(name) or fetch(f'https://gitlab.com/bignutty/google-weather-icons/-/raw/{ref}/{prefix}/{name}')
        assert ElementTree.fromstring(data).tag.endswith('svg'), name
        out = root / name
        out.parent.mkdir(parents=True,exist_ok=True)
        out.write_bytes(data)
        print(version,name,len(data))
