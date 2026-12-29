# LoMaps fork of the mapsforge map writer (based on 0.31.0)

Branch `lomaps-writer-0.31.0`, version `0.31.0-lomaps3`. Only the map writer changes; the file format is unchanged, so every
mapsforge reader (Locus Map included) reads the maps as before.

## `zoom-disappear` in the tag mapping

```xml
<osm-tag key="ne_min_zoom" value="4" zoom-appear="4" zoom-disappear="9"/>
```

An entity is written into a zoom interval (sub-file) only if `zoom-appear <= interval max` (as before) **and**
`zoom-disappear >= interval min`. `zoom-disappear` of an entity is the lowest value among all its tags, renderable or not;
without the attribute nothing changes. The granularity is the zoom interval: with `zoom-interval-conf=...,8,7,9,10,10,11,...`
an entity with `zoom-disappear="9"` is still in the 7–9 sub-file and absent from 10–11 and above.

Used for the Natural Earth low-zoom overview (`ne_*` tags), which otherwise also fills the detailed sub-files.

## 50 MB buffers

`POI_DATA_BUFFER_SIZE`, `TILE_BUFFER_SIZE` and `WAY_DATA_BUFFER_SIZE` in `MapFileWriter` are 50 MB instead of 10 MB
(BufferOverflowException in `processTile()` on large regions; before the fork this was a bytecode patch of the official jar).

## `way-clipping` in the tag mapping (0.31.0-lomaps3)

```xml
<osm-tag key="railway" value="rail" zoom-appear="10" way-clipping="false"/>
```

A line (not a polygon) with such a tag is stored whole in every tile it touches instead of being clipped to the tile plus
`bbox-enlargement`. Clipped copies of neighbouring tiles overlap and start at different points, so where a reader draws both,
their dashes are out of phase and fill each other's gaps (railways along a base-tile edge in Locus on the Jolla J2). Whole
copies start at the same vertex, so the dashes coincide. Costs file size: not for long lines without dashes (contours).

## Build

Only `mapsforge-core` and `mapsforge-map-writer` are included in `settings.gradle` (the Android modules need the Android SDK).

```
gradlew :mapsforge-map-writer:fatJar
```

gives `mapsforge-map-writer/build/libs/mapsforge-map-writer-0.31.0-lomaps3-jar-with-dependencies.jar` (osmosis plugin).

License: LGPL-3.0, like mapsforge (see COPYING.LESSER).
