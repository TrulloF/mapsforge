/*
 * LoMaps fork.
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Lesser General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY
 * WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A
 * PARTICULAR PURPOSE. See the GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License along with
 * this program. If not, see <http://www.gnu.org/licenses/>.
 */
package org.mapsforge.map.writer.util;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;

import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.MultiLineString;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.TopologyException;
import org.locationtech.jts.geom.util.LineStringExtracter;
import org.locationtech.jts.geom.util.PolygonExtracter;
import org.mapsforge.map.writer.model.TDWay;
import org.mapsforge.map.writer.model.TileCoordinate;

import java.util.Objects;
import java.util.concurrent.ExecutionException;

/**
 * Clipping a coastline with 200,000 points to every tile it touches means going through all points for every tile.
 * This class cuts large geometries step by step: the blocks of zoom level n are cut from the blocks of level n-1, and a
 * tile is cut from the block above it, which only has the points of its surroundings.
 * <p>
 * Blocks overlap the tiles inside them on all sides, so the edges of a block never reach a tile and the points
 * in a tile are the same as if it had been cut from the whole geometry.
 */
public final class LargeGeometryClipper {
    /**
     * Geometries up to this number of points are not divided any further.
     */
    static final int MAX_POINTS = 500;

    // 8 million points are about 300 MB
    private static final long CACHE_SIZE_IN_POINTS = 8_000_000;
    // additional overlap of the blocks as a fraction of their size
    private static final double BLOCK_MARGIN = 0.05;

    private static final class Key {
        private final TDWay way;
        private final byte zoom;
        private final int x;
        private final int y;

        Key(TDWay way, byte zoom, int x, int y) {
            this.way = way;
            this.zoom = zoom;
            this.x = x;
            this.y = y;
        }

        @Override
        public boolean equals(Object obj) {
            if (!(obj instanceof Key)) {
                return false;
            }
            Key other = (Key) obj;
            return this.x == other.x && this.y == other.y && this.zoom == other.zoom && this.way.equals(other.way);
        }

        @Override
        public int hashCode() {
            return Objects.hash(this.way, this.zoom, this.x, this.y);
        }
    }

    private final Cache<Key, Geometry> blocks = CacheBuilder.newBuilder()
            .concurrencyLevel(4)
            .maximumWeight(CACHE_SIZE_IN_POINTS)
            .weigher((Key key, Geometry geometry) -> geometry.getNumPoints() + 16)
            .build();
    private final int enlargementInMeter;

    public LargeGeometryClipper(int enlargementInMeter) {
        this.enlargementInMeter = enlargementInMeter;
    }

    /**
     * Reduces a geometry to the surroundings of a tile.
     *
     * @param way      the way
     * @param geometry the valid geometry of the way
     * @param tile     the tile
     * @return a valid geometry which is equal to the given one in the enlarged tile
     */
    public Geometry reduceToSurroundings(TDWay way, Geometry geometry, TileCoordinate tile) {
        if (tile.getZoomlevel() == 0 || geometry.getNumPoints() <= MAX_POINTS) {
            return geometry;
        }
        return getBlock(way, geometry, (byte) (tile.getZoomlevel() - 1), tile.getX() >> 1, tile.getY() >> 1);
    }

    private Geometry getBlock(TDWay way, Geometry geometry, byte zoom, int x, int y) {
        try {
            return this.blocks.get(new Key(way, zoom, x, y), () -> {
                Geometry parent = zoom == 0 ? geometry : getBlock(way, geometry, (byte) (zoom - 1), x >> 1, y >> 1);
                return parent.getNumPoints() <= MAX_POINTS ? parent : cut(parent, zoom, x, y);
            });
        } catch (ExecutionException e) {
            throw new IllegalStateException(e);
        }
    }

    private Geometry cut(Geometry geometry, byte zoom, int x, int y) {
        Envelope envelope = GeoUtils.tileToJTSGeometry(x, y, zoom, this.enlargementInMeter).getEnvelopeInternal();
        envelope.expandBy(envelope.getWidth() * BLOCK_MARGIN, envelope.getHeight() * BLOCK_MARGIN);
        if (envelope.contains(geometry.getEnvelopeInternal())) {
            return geometry;
        }

        try {
            Geometry ret = geometry.getFactory().toGeometry(envelope).intersection(geometry);
            // the block may touch the geometry with its edge or corner only, these points and lines are not needed
            if (geometry instanceof Polygon || geometry instanceof MultiPolygon) {
                if (!(ret instanceof Polygon || ret instanceof MultiPolygon)) {
                    ret = geometry.getFactory().createMultiPolygon(
                            (Polygon[]) PolygonExtracter.getPolygons(ret).toArray(new Polygon[0]));
                }
            } else if (!(ret instanceof LineString || ret instanceof MultiLineString)) {
                ret = geometry.getFactory().createMultiLineString(
                        (LineString[]) LineStringExtracter.getLines(ret).toArray(new LineString[0]));
            }
            return ret.isValid() ? ret : geometry;
        } catch (TopologyException e) {
            // slower, but always possible: go on with the larger geometry
            return geometry;
        }
    }
}
