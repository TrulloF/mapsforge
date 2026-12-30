package org.mapsforge.map.writer.util;

import org.junit.Assert;
import org.junit.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LinearRing;
import org.mapsforge.core.util.MercatorProjection;
import org.mapsforge.map.writer.model.TDNode;
import org.mapsforge.map.writer.model.TDWay;
import org.mapsforge.map.writer.model.TileCoordinate;
import org.mapsforge.map.writer.model.WayDataBlock;

import java.util.ArrayList;
import java.util.List;

public class LargeGeometryClipperTest {
    private static final GeometryFactory FACTORY = new GeometryFactory();
    private static final int ENLARGEMENT = 100;

    /**
     * A ring with a jagged edge around 57.3 N, 6.2 W, rounded to microdegrees like in the map writer.
     */
    private static Coordinate[] jaggedRing(double lon, double lat, double radius, int points) {
        Coordinate[] ring = new Coordinate[points + 1];
        for (int i = 0; i < points; i++) {
            double angle = 2 * Math.PI * i / points;
            double r = radius * (1 + 0.1 * Math.sin(37 * angle) + 0.03 * Math.sin(911 * angle));
            ring[i] = new Coordinate(Math.rint((lon + r * Math.cos(angle)) * 1e6) / 1e6,
                    Math.rint((lat + r / 2 * Math.sin(angle)) * 1e6) / 1e6);
        }
        ring[points] = ring[0];
        return ring;
    }

    private static List<List<Integer>> toLists(Geometry geometry) {
        List<List<Integer>> lists = new ArrayList<>();
        for (WayDataBlock block : GeoUtils.toWayDataBlockList(geometry)) {
            lists.add(block.getOuterWay());
            if (block.getInnerWays() != null) {
                lists.addAll(block.getInnerWays());
            }
        }
        return lists;
    }

    private static void assertSameTiles(Geometry geometry, byte zoom) {
        Assert.assertTrue(geometry.isValid());
        TDWay way = new TDWay(1, (byte) 0, null, null, null, new TDNode[0]);
        LargeGeometryClipper clipper = new LargeGeometryClipper(ENLARGEMENT);
        int left = MercatorProjection.longitudeToTileX(-6.55, zoom);
        int right = MercatorProjection.longitudeToTileX(-5.85, zoom);
        int top = MercatorProjection.latitudeToTileY(57.48, zoom);
        int bottom = MercatorProjection.latitudeToTileY(57.12, zoom);
        int reduced = 0;
        int filled = 0;
        for (int x = left; x <= right; x++) {
            for (int y = top; y <= bottom; y++) {
                Geometry tile = GeoUtils.tileToJTSGeometry(x, y, zoom, ENLARGEMENT);
                Geometry part = clipper.reduceToSurroundings(way, geometry, new TileCoordinate(x, y, zoom));
                List<List<Integer>> expected = toLists(GeoUtils.clipToTile(way, geometry, tile));
                Assert.assertEquals("tile " + x + "/" + y, expected, toLists(GeoUtils.clipValidToTile(way, part, tile)));
                reduced += part.getNumPoints() < geometry.getNumPoints() / 4 ? 1 : 0;
                filled += expected.isEmpty() ? 0 : 1;
            }
        }
        Assert.assertTrue(filled > 20);
        Assert.assertTrue(reduced > 20);
    }

    @Test
    public void polygonWithHoles() {
        LinearRing outer = FACTORY.createLinearRing(jaggedRing(-6.2, 57.3, 0.25, 20000));
        LinearRing[] holes = {
                FACTORY.createLinearRing(jaggedRing(-6.2, 57.3, 0.08, 6000)),
                FACTORY.createLinearRing(jaggedRing(-6.32, 57.3, 0.004, 100))
        };
        assertSameTiles(FACTORY.createPolygon(outer, holes), (byte) 12);
    }

    @Test
    public void line() {
        assertSameTiles(FACTORY.createLineString(jaggedRing(-6.2, 57.3, 0.25, 20000)), (byte) 12);
    }
}
