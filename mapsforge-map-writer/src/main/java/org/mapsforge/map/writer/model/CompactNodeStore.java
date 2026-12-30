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
package org.mapsforge.map.writer.model;

import java.util.ArrayList;
import java.util.List;

import gnu.trove.map.hash.TLongIntHashMap;

/**
 * Id and position of nodes in primitive arrays (16 bytes per node), addressed by the order in which they were added.
 * Input sorted by id is looked up by binary search; nodes that arrive out of order go through a hash map.
 * <p>
 * Not thread-safe while nodes are added, afterwards safe for concurrent reads.
 */
public final class CompactNodeStore implements NodeResolver {
    private static final int CHUNK_BITS = 20;
    private static final int CHUNK_SIZE = 1 << CHUNK_BITS;
    private static final int CHUNK_MASK = CHUNK_SIZE - 1;
    private static final int NOT_FOUND = -1;

    private final List<long[]> ids = new ArrayList<>();
    private final List<int[]> latitudes = new ArrayList<>();
    private final List<int[]> longitudes = new ArrayList<>();
    private int size;

    // highest id of the ascending sequence and the nodes that did not fit into it
    private long maxId = Long.MIN_VALUE;
    private TLongIntHashMap unordered;

    // position after the last hit: consecutive way nodes usually have consecutive ids
    private int next;

    /**
     * Adds a node. A node that is already stored is replaced.
     */
    public void add(long id, int latitude, int longitude) {
        if (this.size > 0 && id <= this.maxId) {
            int known = indexOf(id);
            if (known != NOT_FOUND) {
                this.latitudes.get(known >> CHUNK_BITS)[known & CHUNK_MASK] = latitude;
                this.longitudes.get(known >> CHUNK_BITS)[known & CHUNK_MASK] = longitude;
                return;
            }
            if (this.unordered == null) {
                this.unordered = new TLongIntHashMap(1024, 0.5f, Long.MIN_VALUE, NOT_FOUND);
            }
            this.unordered.put(id, this.size);
        } else {
            this.maxId = id;
        }

        int chunk = this.size >> CHUNK_BITS;
        if (chunk == this.ids.size()) {
            this.ids.add(new long[CHUNK_SIZE]);
            this.latitudes.add(new int[CHUNK_SIZE]);
            this.longitudes.add(new int[CHUNK_SIZE]);
        }
        int offset = this.size & CHUNK_MASK;
        this.ids.get(chunk)[offset] = id;
        this.latitudes.get(chunk)[offset] = latitude;
        this.longitudes.get(chunk)[offset] = longitude;
        if (this.size == Integer.MAX_VALUE) {
            throw new IllegalStateException("too many nodes");
        }
        this.size++;
    }

    /**
     * @return the index of the node or -1 if it is unknown. Not thread-safe.
     */
    public int indexOf(long id) {
        if (this.next < this.size && getId(this.next) == id) {
            return this.next++;
        }
        int index = this.unordered != null ? this.unordered.get(id) : NOT_FOUND;
        if (index == NOT_FOUND) {
            index = this.unordered == null ? search(id) : searchWithGaps(id);
        }
        if (index != NOT_FOUND) {
            this.next = index + 1;
        }
        return index;
    }

    private int search(long id) {
        int low = 0;
        int high = this.size - 1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            long midId = getId(mid);
            if (midId < id) {
                low = mid + 1;
            } else if (midId > id) {
                high = mid - 1;
            } else {
                return mid;
            }
        }
        return NOT_FOUND;
    }

    /**
     * Binary search that steps over entries which are not part of the ascending sequence.
     */
    private int searchWithGaps(long id) {
        int low = 0;
        int high = this.size - 1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            int probe = mid;
            while (probe >= low && this.unordered.containsKey(getId(probe))) {
                probe--;
            }
            if (probe < low) {
                low = mid + 1;
                continue;
            }
            long probeId = getId(probe);
            if (probeId < id) {
                low = mid + 1;
            } else if (probeId > id) {
                high = probe - 1;
            } else {
                return probe;
            }
        }
        return NOT_FOUND;
    }

    public long getId(int index) {
        return this.ids.get(index >> CHUNK_BITS)[index & CHUNK_MASK];
    }

    public int getLatitude(int index) {
        return this.latitudes.get(index >> CHUNK_BITS)[index & CHUNK_MASK];
    }

    public int getLongitude(int index) {
        return this.longitudes.get(index >> CHUNK_BITS)[index & CHUNK_MASK];
    }

    public int size() {
        return this.size;
    }

    /**
     * @return a node with id and position only, or null if it is unknown
     */
    @Override
    public TDNode getNode(long id) {
        int index = indexOf(id);
        return index == NOT_FOUND ? null : createNode(index);
    }

    TDNode createNode(int index) {
        return new TDNode(getId(index), getLatitude(index), getLongitude(index), (short) 0, (byte) 5, null, null);
    }
}
