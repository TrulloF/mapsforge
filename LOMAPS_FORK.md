# LoMaps fork of the mapsforge map writer (based on 0.31.0)

Branch `lomaps-writer-0.31.0`, version `0.31.0-lomaps2`. Only the map writer changes; the file format is unchanged, so every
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

## Build

Only `mapsforge-core` and `mapsforge-map-writer` are included in `settings.gradle` (the Android modules need the Android SDK).

```
gradlew :mapsforge-map-writer:fatJar
```

gives `mapsforge-map-writer/build/libs/mapsforge-map-writer-0.31.0-lomaps2-jar-with-dependencies.jar` (osmosis plugin).

License: LGPL-3.0, like mapsforge (see COPYING.LESSER).
