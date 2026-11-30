"""Export this five-icon SVG subset to Android vectors (stdlib only).

Run from any directory: python3 android/artwork/reactions/export_drawables.py
SVG paths and user-space linear gradients are the editable source of truth.
"""
from pathlib import Path
import xml.etree.ElementTree as ET

ANDROID = 'http://schemas.android.com/apk/res/android'
AAPT = 'http://schemas.android.com/aapt'
SVG = '{http://www.w3.org/2000/svg}'
ET.register_namespace('android', ANDROID)
ET.register_namespace('aapt', AAPT)
NAMES = ('recommend', 'like', 'moved', 'angry', 'sad')
ATTRIBUTES = {'d': 'pathData', 'fill': 'fillColor', 'stroke': 'strokeColor',
              'stroke-width': 'strokeWidth', 'stroke-linecap': 'strokeLineCap',
              'stroke-linejoin': 'strokeLineJoin', 'fill-opacity': 'fillAlpha',
              'stroke-opacity': 'strokeAlpha'}

def android(values):
    return {f'{{{ANDROID}}}{key}': value for key, value in values.items()}

def export(source, target):
    root = ET.parse(source).getroot()
    if root.get('viewBox') != '0 0 64 64':
        raise ValueError(f'{source}: expected the common 64-unit grid')
    gradients = {g.attrib['id']: g for g in root.findall(f'{SVG}defs/{SVG}linearGradient')}
    vector = ET.Element('vector', android({'width': '36dp', 'height': '36dp',
                                         'viewportWidth': '64', 'viewportHeight': '64'}))
    for element in root:
        if element.tag == SVG + 'defs':
            continue
        if element.tag != SVG + 'path' or set(element.attrib) - ATTRIBUTES.keys():
            raise ValueError(f'{source}: unsupported SVG element or attribute')
        values = {}
        gradient_id = None
        for key, value in element.attrib.items():
            if key == 'fill' and value.startswith('url(#'):
                gradient_id = value[5:-1]
            else:
                values[ATTRIBUTES[key]] = '#00000000' if value == 'none' else value
        node = ET.SubElement(vector, 'path', android(values))
        if gradient_id:
            g = gradients[gradient_id]
            if g.get('gradientUnits') != 'userSpaceOnUse':
                raise ValueError(f'{source}: gradient must use SVG view-box coordinates')
            attr = ET.SubElement(node, f'{{{AAPT}}}attr', {'name': 'android:fillColor'})
            gradient = ET.SubElement(attr, 'gradient', android({'type': 'linear',
                'startX': g.attrib['x1'], 'startY': g.attrib['y1'],
                'endX': g.attrib['x2'], 'endY': g.attrib['y2']}))
            for stop in g:
                ET.SubElement(gradient, 'item', android({'offset': stop.attrib['offset'],
                                                       'color': stop.attrib['stop-color']}))
    ET.indent(vector, space='    ')
    target.write_text(ET.tostring(vector, encoding='unicode') + '\n')

if __name__ == '__main__':
    sources = Path(__file__).resolve().parent
    target_dir = sources.parents[1] / 'app/src/main/res/drawable'
    for name in NAMES:
        export(sources / f'{name}.svg', target_dir / f'ic_reaction_{name}.xml')
    print(f'Exported {len(NAMES)} reaction vectors')
