"""Regenerate the source-loader-safe embedded HTML from the standalone tracker."""
from pathlib import Path
import base64
import gzip
import textwrap

folder = Path(__file__).resolve().parent
encoded = base64.b64encode(gzip.compress((folder / 'KSP-PvP-Progress-Tracker.html').read_bytes(), mtime=0)).decode('ascii')
parts = textwrap.wrap(encoded, 100)
expression = '\n'.join('        "' + part + '"' + (' +' if i < len(parts) - 1 else ';') for i, part in enumerate(parts))
(folder.parent / 'PvpTrackerPage.java').write_text('''package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.zip.GZIPInputStream;

/** Generated from tracker/KSP-PvP-Progress-Tracker.html for source-only plugin loading. */
final class PvpTrackerPage {
    private PvpTrackerPage() {}
    private static final String GZIP_BASE64 =
''' + expression + '''
    static byte[] bytes() throws IOException {
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(GZIP_BASE64)))) {
            return in.readAllBytes();
        }
    }
}
''', encoding='utf-8')
