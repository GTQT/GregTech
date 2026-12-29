package gregtech.common.mui.prospector;

import gregtech.core.network.packets.PacketProspecting;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.TreeMap;
import java.util.function.Function;

public final class ProspectorResults {

    public static final String ALL = "[all]";

    public final ProspectorGrid grid;
    public final ProspectorMode mode;
    private final PacketProspecting[] chunks;
    private final Map<String, String> names = new HashMap<>();
    private final List<String> rows = new ArrayList<>();
    private String search = "";
    private String selected = ALL;
    private int lastClick = -1;
    private long clickTime;

    public ProspectorResults(int radius, PacketProspecting first) {
        grid = new ProspectorGrid(radius, first.posX, first.posZ);
        chunks = new PacketProspecting[grid.side * grid.side];
        mode = first.mode;
        rows.add(ALL);
    }

    public int add(PacketProspecting packet, Function<String, String> resolveName) {
        int index = grid.index(packet.chunkX, packet.chunkZ);
        if (index < 0 || packet.mode != mode || packet.playerChunkX != grid.originChunkX ||
                packet.playerChunkZ != grid.originChunkZ || chunks[index] != null) return -1;
        chunks[index] = packet;
        if (mode != ProspectorMode.POLLUTION) {
            int before = names.size();
            for (String key : packet.ores) names.computeIfAbsent(key, resolveName);
            if (before != names.size()) filter(search);
        }
        return index;
    }

    public PacketProspecting chunk(int index) {
        return index < 0 || index >= chunks.length ? null : chunks[index];
    }

    public void filter(String text) {
        search = text;
        String query = text.toLowerCase(Locale.ROOT);
        rows.clear();
        rows.add(ALL);
        names.keySet().stream()
                .filter(key -> key.toLowerCase(Locale.ROOT).contains(query) ||
                        names.get(key).toLowerCase(Locale.ROOT).contains(query))
                .sorted(Comparator.comparing((String key) -> names.get(key), String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Comparator.naturalOrder()))
                .forEach(rows::add);
    }

    public int size() {
        return rows.size();
    }

    public String row(int index) {
        return index >= 0 && index < rows.size() ? rows.get(index) : null;
    }

    public String name(String key) {
        return names.getOrDefault(key, key);
    }

    public boolean select(String key) {
        if (selected.equals(key) || !(ALL.equals(key) || names.containsKey(key))) return false;
        selected = key;
        lastClick = -1;
        return true;
    }

    public String selected() {
        return selected;
    }

    public boolean matches(String key) {
        return key != null && (ALL.equals(selected) || selected.equals(key));
    }

    public boolean doubleClick(int index, long now) {
        if (chunk(index) == null) {
            lastClick = -1;
            return false;
        }
        if (lastClick == index && now >= clickTime && now - clickTime < 400) {
            lastClick = -1;
            return true;
        }
        lastClick = index;
        clickTime = now;
        return false;
    }

    public Sample sample(int index) {
        Sample sample = new Sample();
        PacketProspecting packet = chunk(index);
        if (packet == null || !mode.isOreMode()) return sample;
        for (Map<Integer, String>[] columns : packet.map) {
            for (Map<Integer, String> column : columns) {
                if (column == null) continue;
                column.forEach((y, key) -> {
                    if (matches(key)) sample.add(key, y);
                });
            }
        }
        return sample;
    }

    public static final class Sample {

        private final Map<String, Heights> ores = new TreeMap<>();
        private final Heights total = new Heights();

        private void add(String key, int y) {
            ores.computeIfAbsent(key, ignored -> new Heights()).add(y);
            total.add(y);
        }

        public Map<String, Heights> ores() {
            return ores;
        }

        public OptionalInt height() {
            return total.count == 0 ? OptionalInt.empty() : OptionalInt.of(total.average());
        }
    }

    public static final class Heights {

        private long sum;
        private int count;

        private void add(int y) {
            sum += y;
            count++;
        }

        public int count() {
            return count;
        }

        public int average() {
            return (int) (sum / count);
        }
    }
}
