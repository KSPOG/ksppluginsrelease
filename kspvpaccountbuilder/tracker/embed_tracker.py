"""Regenerate the source-loader-safe embedded HTML from the standalone tracker."""
from pathlib import Path
import base64
import gzip
import textwrap
import json
import re

folder = Path(__file__).resolve().parent
page = folder / 'KSP-PvP-Progress-Tracker.html'
html = page.read_text(encoding='utf-8')
catalog = json.dumps(json.loads((folder / 'quest_catalog.json').read_text(encoding='utf-8')), ensure_ascii=False, separators=(',', ':')).replace('<', '\\u003c')
for label, content in [('QUEST CATALOG', 'const QUEST_CATALOG='+catalog+';'), ('QUEST PLANNER', (folder / 'quest_planner.js').read_text(encoding='utf-8').rstrip())]:
    begin, end = '// BEGIN GENERATED '+label, '// END GENERATED '+label
    pattern = re.escape(begin)+r'.*?'+re.escape(end)
    html, count = re.subn(pattern, lambda _: begin+'\n'+content+'\n'+end, html, flags=re.S)
    if count != 1: raise ValueError('Missing or duplicate '+label+' marker')
page.write_text(html, encoding='utf-8')
encoded = base64.b64encode(gzip.compress(page.read_bytes(), mtime=0)).decode('ascii')
parts = textwrap.wrap(encoded, 12000)
expression = '\n'.join('        "' + part + '"' + (',' if i < len(parts) - 1 else ');') for i, part in enumerate(parts))
(folder.parent / 'PvpTrackerPage.java').write_text('''package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.zip.GZIPInputStream;

/** Generated from tracker/KSP-PvP-Progress-Tracker.html for source-only plugin loading. */
final class PvpTrackerPage {
    private PvpTrackerPage() {}
    private static final String GZIP_BASE64 = String.join("",
''' + expression + '''
    static byte[] bytes() throws IOException {
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(GZIP_BASE64)))) {
            return in.readAllBytes();
        }
    }
}
''', encoding='utf-8')
