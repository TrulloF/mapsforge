package org.mapsforge.map.writer.model;

import org.junit.Assert;
import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

public class CompactNodeStoreTest {
    @Test
    public void ascendingIdsAcrossChunks() {
        CompactNodeStore store = new CompactNodeStore();
        int n = (1 << 20) + 1000;
        for (int i = 0; i < n; i++) {
            store.add(-90_000_000_000L + 3L * i, i, -i);
        }
        Assert.assertEquals(n, store.size());
        for (int i = n - 1; i >= 0; i -= 777) {
            Assert.assertEquals(i, store.indexOf(-90_000_000_000L + 3L * i));
            Assert.assertEquals(-1, store.indexOf(-90_000_000_000L + 3L * i + 1));
        }
        TDNode node = store.getNode(-90_000_000_000L + 3L * (n - 1));
        Assert.assertEquals(n - 1, node.getLatitude());
        Assert.assertEquals(1 - n, node.getLongitude());
        Assert.assertNull(store.getNode(1));
    }

    @Test
    public void unorderedAndRepeatedIds() {
        Random random = new Random(1);
        CompactNodeStore store = new CompactNodeStore();
        Map<Long, Integer> expected = new HashMap<>();
        for (int i = 0; i < 20000; i++) {
            long id = random.nextInt(3) == 0 ? random.nextInt(60000) - 30000 : 3L * i - 30000;
            store.add(id, i, i);
            expected.put(id, i);
        }
        Assert.assertEquals(expected.size(), store.size());
        for (long id = -31000; id < 61000; id++) {
            TDNode node = store.getNode(id);
            Integer latitude = expected.get(id);
            Assert.assertEquals(latitude == null, node == null);
            if (node != null) {
                Assert.assertEquals(id, node.getId());
                Assert.assertEquals(latitude.intValue(), node.getLatitude());
            }
        }
    }
}
