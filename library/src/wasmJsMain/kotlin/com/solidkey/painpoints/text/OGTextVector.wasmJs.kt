package com.solidkey.painpoints.text

import com.solidkey.painpoints.shape.OGPoint

/**
 * Renders [text] to an offscreen canvas at EM=1000px, runs marching-squares on the alpha channel
 * to extract glyph contours, downsamples to ~[quality] pts/em, and returns a flat string:
 *   "widthEm,topEm,bottomEm[;x0,y0,x1,y1,...]*"
 * Coordinates are in em space (y=0 at baseline, +y down). One semicolon-delimited section per contour.
 */
@JsFun("""
(text, weight, styleStr, family, quality) => {
    if (!text || !text.trim()) return '0,0,0';
    const EM = 1000;
    const PAD = 60;

    const canvas = document.createElement('canvas');
    const ctx = canvas.getContext('2d');
    const fStr = [weight, styleStr].filter(Boolean).join(' ') + ' ' + EM + 'px ' + (family || 'sans-serif');
    ctx.font = fStr;
    const m = ctx.measureText(text);
    const ascent  = m.fontBoundingBoxAscent  != null ? m.fontBoundingBoxAscent  : EM * 0.78;
    const descent = m.fontBoundingBoxDescent != null ? m.fontBoundingBoxDescent : EM * 0.22;
    const advance = m.width;

    const W  = Math.ceil(advance) + PAD * 2 + 2;
    const H  = Math.ceil(ascent + descent) + PAD * 2 + 2;
    const bY = Math.ceil(ascent) + PAD;

    canvas.width = W; canvas.height = H;
    ctx.font = fStr;
    ctx.fillStyle = '#fff';
    ctx.fillText(text, PAD, bY);

    const rgba   = ctx.getImageData(0, 0, W, H).data;
    const THRESH = 64;
    function alp(x, y) { return rgba[(y * W + x) * 4 + 3]; }

    // Marching squares — coordinates stored *2 so midpoints stay integer.
    // segs[2i] = from-point, segs[2i+1] = to-point (each is [x2, y2]).
    const segs = [];
    for (let cy = 0; cy < H - 1; cy++) {
        for (let cx = 0; cx < W - 1; cx++) {
            const tl = alp(cx,cy)>THRESH?8:0, tr = alp(cx+1,cy)>THRESH?4:0;
            const br = alp(cx+1,cy+1)>THRESH?2:0, bl = alp(cx,cy+1)>THRESH?1:0;
            const s  = tl | tr | br | bl;
            if (s === 0 || s === 15) continue;
            const tx=2*cx+1, ty=2*cy,   rx=2*cx+2, ry=2*cy+1;
            const bx=2*cx+1, by2=2*cy+2, lx=2*cx,   ly=2*cy+1;
            switch (s) {
                case  1: segs.push([lx,ly],[bx,by2]); break;
                case  2: segs.push([bx,by2],[rx,ry]); break;
                case  3: segs.push([lx,ly],[rx,ry]); break;
                case  4: segs.push([tx,ty],[rx,ry]); break;
                case  5: segs.push([tx,ty],[rx,ry]); segs.push([lx,ly],[bx,by2]); break;
                case  6: segs.push([tx,ty],[bx,by2]); break;
                case  7: segs.push([tx,ty],[lx,ly]); break;
                case  8: segs.push([tx,ty],[lx,ly]); break;
                case  9: segs.push([tx,ty],[bx,by2]); break;
                case 10: segs.push([tx,ty],[lx,ly]); segs.push([bx,by2],[rx,ry]); break;
                case 11: segs.push([tx,ty],[rx,ry]); break;
                case 12: segs.push([lx,ly],[rx,ry]); break;
                case 13: segs.push([bx,by2],[rx,ry]); break;
                case 14: segs.push([lx,ly],[bx,by2]); break;
            }
        }
    }

    const nSegs = segs.length >> 1;
    if (nSegs === 0) return advance/EM + ',' + (-ascent/EM) + ',' + (descent/EM);

    // Chain segments into closed polygons via endpoint map.
    // Key: y2 * W2 + x2 (integer). Value: list of (segIdx*2 + end) encodings.
    const W2 = (W + 1) * 2;
    const edgeMap = new Map();
    function addRef(x2, y2, enc) {
        const k = y2 * W2 + x2;
        let arr = edgeMap.get(k);
        if (!arr) { arr = []; edgeMap.set(k, arr); }
        arr.push(enc);
    }
    for (let i = 0; i < nSegs; i++) {
        addRef(segs[i*2][0],   segs[i*2][1],   i*2);    // from-end
        addRef(segs[i*2+1][0], segs[i*2+1][1], i*2+1);  // to-end
    }

    const used = new Uint8Array(nSegs);
    const polygons = [];

    for (let si = 0; si < nSegs; si++) {
        if (used[si]) continue;
        used[si] = 1;
        const poly = [segs[si*2], segs[si*2+1]];
        let tail = segs[si*2+1];

        for (;;) {
            const refs = edgeMap.get(tail[1] * W2 + tail[0]);
            if (!refs) break;
            let found = false;
            for (const enc of refs) {
                const ni = enc >> 1;
                if (used[ni]) continue;
                used[ni] = 1;
                // even enc → ref stored for from-end → traverse to to-end, and vice versa
                tail = (enc & 1) === 0 ? segs[ni*2+1] : segs[ni*2];
                poly.push(tail);
                found = true;
                break;
            }
            if (!found) break;
        }

        if (poly.length >= 6) polygons.push(poly);
    }

    // Downsample: ~quality points per em. At EM=1000px, one marching-squares step ≈ 1px = 0.001em.
    const step = Math.max(1, Math.round(EM / quality / 2));
    const parts = [advance/EM + ',' + (-ascent/EM) + ',' + (descent/EM)];
    for (const poly of polygons) {
        const coords = [];
        for (let i = 0; i < poly.length; i += step) {
            const p = poly[i];
            coords.push((p[0]/2 - PAD) / EM);
            coords.push((p[1]/2 - bY)  / EM);
        }
        if (coords.length >= 6) parts.push(coords.join(','));
    }
    return parts.join(';');
}
""")
private external fun vectorizeTextJs(
    text: String,
    weight: String,
    styleStr: String,
    family: String,
    quality: Int,
): String

actual fun ogVectorizeText(text: String, font: OGTextFont, quality: Int): OGTextOutline {
    if (text.isEmpty()) return OGTextOutline.Empty

    val weight    = if (font.bold) "bold" else ""
    val styleStr  = if (font.italic) "italic" else ""
    val family    = font.family ?: ""

    val raw = vectorizeTextJs(text, weight, styleStr, family, quality)
    // Format: "widthEm,topEm,bottomEm[;x0,y0,x1,y1,...]*"
    val sections = raw.split(";")
    val meta = sections.firstOrNull()?.split(",") ?: return OGTextOutline.Empty
    if (meta.size < 3) return OGTextOutline.Empty

    val widthEm  = meta[0].toFloatOrNull() ?: return OGTextOutline.Empty
    val topEm    = meta[1].toFloatOrNull() ?: return OGTextOutline.Empty
    val bottomEm = meta[2].toFloatOrNull() ?: return OGTextOutline.Empty

    val contours = sections.drop(1).mapNotNull { section ->
        if (section.isEmpty()) return@mapNotNull null
        val coords = section.split(",").mapNotNull { it.toFloatOrNull() }
        if (coords.size < 6 || coords.size % 2 != 0) return@mapNotNull null
        coords.chunked(2).map { (x, y) -> OGPoint(x, y) }
    }

    return OGTextOutline(contours, widthEm, topEm, bottomEm)
}
