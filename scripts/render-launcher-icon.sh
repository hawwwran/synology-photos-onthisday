#!/usr/bin/env bash
#
# Renders the launcher icon's bitmap layer and the F-Droid listing icon from
# fastlane/icon-source.png. The outputs are committed; run this again only when the source
# changes.
#
# The geometry is measured on the current source and has to be measured again for a new one.
# The flower's bounding box is centred at (624, 605) and reaches 409 px out from that centre.
# Mapping 409 px to 29dp keeps the flower off the edge of round masks, as the vector icon it
# replaced did, which makes the 108dp adaptive layer 1524 px. The source is only 1254 px wide,
# so the margin beyond it is filled by mirroring the felt. That margin lies outside the 72dp a
# launcher shows and appears only while a launcher moves the layer.
#
# The bitmaps go to mipmap-*, not drawable-*, so that a launcher can pick a denser one than the
# screen density, the same as Android Studio's Image Asset tool does.

set -euo pipefail

command -v convert ffmpeg >/dev/null
ffmpeg -hide_banner -encoders 2>/dev/null | grep libwebp >/dev/null || { echo "ffmpeg has no libwebp" >&2; exit 1; }

REPO="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SRC="$REPO/fastlane/icon-source.png"
RES="$REPO/app/src/main/res"
LISTING_ICON="$REPO/fastlane/metadata/android/en-US/images/icon.png"

LAYER_PX=1524          # 108dp
VISIBLE_PX=1016        # 72dp
LAYER_ORIGIN="-138-157" # the layer's top-left corner in source pixels: (624, 605) - 1524/2

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

convert "$SRC" -virtual-pixel mirror \
    -set option:distort:viewport "${LAYER_PX}x${LAYER_PX}${LAYER_ORIGIN}" -distort SRT 0 +repage \
    "$TMP/layer.png"

# ffmpeg encodes the WebP because ImageMagick 6's WebP writer ignores -quality and its fixed
# setting smears the felt texture.
for density_px in mdpi:108 hdpi:162 xhdpi:216 xxhdpi:324 xxxhdpi:432; do
    density="${density_px%%:*}"
    px="${density_px#*:}"
    mkdir -p "$RES/mipmap-$density"
    convert "$TMP/layer.png" -resize "${px}x${px}" -strip "$TMP/$density.png"
    ffmpeg -loglevel error -y -i "$TMP/$density.png" -c:v libwebp -quality 90 -compression_level 6 \
        "$RES/mipmap-$density/ic_launcher_foreground.webp"
done

convert "$TMP/layer.png" -gravity center -crop "${VISIBLE_PX}x${VISIBLE_PX}+0+0" +repage \
    -resize 512x512 -alpha off -depth 8 -strip \
    "$LISTING_ICON"
