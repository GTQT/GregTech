package gregtech.common.pipelike.heat.net;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IHeatable;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.capability.impl.RecipeFailureCode;
import gregtech.api.heat.HeatDispatchPlan;
import gregtech.api.heat.HeatPhysicsKernel;
import gregtech.api.heat.IHeatPriorityProvider;
import gregtech.api.heat.IHeatRegulatorCover;
import gregtech.api.heat.IHeatRegulatorCover.ThermalStatus;
import gregtech.api.heat.IThermalEndpoint;
import gregtech.api.heat.OverheatWarning;
import gregtech.api.heat.SensibleHeatLedger;
import gregtech.api.heat.ThermalPriority;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.unification.material.properties.HeatConductorProperties;
import gregtech.api.util.GTLog;
import gregtech.api.util.GTUtility;
import gregtech.api.util.TaskScheduler;
import gregtech.common.pipelike.heat.tile.TileEntityHeatConductor;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;

/**
 * 管道某一面暴露出去的 {@link IHeatable}。
 * <p>
 * 管道只搬运热量、不存储热量，所以这里的"容量"语义是 <b>0</b>：吞吐上限由管道材料的
 * {@link gregtech.api.unification.material.properties.HeatConductorProperties#getHeatTransfer()} 决定，
 * 通过 {@link #transferHeat} 内部限流体现，而不是通过 {@code getHeatCapacity()}。
 */
public class HeatNetHandler implements IHeatable {

    private HeatNet net;
    private RecipeFailureCode lastTransferFailure = RecipeFailureCode.NONE;
    private final OverheatWarning overheatWarning = new OverheatWarning();
    private int lastTransferOverheatLimit;
    private final TileEntityHeatConductor conductor;
    private final EnumFacing facing;

    public HeatNetHandler(HeatNet net, TileEntityHeatConductor conductor, EnumFacing facing) {
        this.net = Objects.requireNonNull(net);
        this.conductor = Objects.requireNonNull(conductor);
        this.facing = facing;
    }

    public HeatNet getNet() {
        return net;
    }

    public void updateNetwork(HeatNet net) {
        this.net = net;
    }

    private Dispatch synchronous;

    @Override
    public long transferHeat(long amount, int sourceTemperature) {
        return transferHeat(amount, sourceTemperature, null);
    }

    public long transferHeat(long amount, int sourceTemperature, @Nullable IHeatRegulatorCover sourceCover) {
        lastTransferOverheatLimit = 0;
        if (net == null || facing == null || amount <= 0 || conductor.isInvalid()) return 0;
        World world = conductor.getWorld();
        if (world == null || world.isRemote || TaskScheduler.isPreviewWorld(world.getClass())) return 0;
        if (synchronous == null) synchronous = new Dispatch();
        return synchronous.transfer(this, amount, sourceTemperature, sourceCover, world.getTotalWorldTime());
    }

    public static long filter(IHeatRegulatorCover cover, long offer, int temperature, long tick, boolean simulate) {
        if (cover == null || offer <= 0) return offer;
        long allowed = cover.filterHeatOffer(offer, temperature, tick, simulate);
        if (!simulate && allowed != offer) throw new IllegalStateException("Regulator violated simulated quota");
        return Math.max(0, Math.min(allowed, offer));
    }

    private void reject(int temperature, int limit, long tick) {
        lastTransferOverheatLimit = limit;
        lastTransferFailure = RecipeFailureCode.PIPE_TEMP_MISMATCH;
        overheatWarning.record(temperature, limit, tick, true);
    }

    @Nullable
    private IHeatRegulatorCover inletCover() {
        return conductor.getCoverableImplementation().getCoverAtSide(facing) instanceof IHeatRegulatorCover cover ?
                cover : null;
    }

    // Owned by one conductor; dispatch writes, reads never mutate budgets or slots.
    public static final class Telemetry {

        private static final class Slot {

            long tick = Long.MIN_VALUE;
            double transferredHu;
            int inMask;
            int outMask;
            int unmetDemandMask;
            boolean throttled;
            boolean overheated;
        }

        private static final Slot EMPTY = new Slot();
        private final Slot even = new Slot();
        private final Slot odd = new Slot();

        private Slot read(long tick) {
            Slot slot = (tick & 1L) == 0 ? even : odd;
            return slot.tick == tick ? slot : EMPTY;
        }

        private Slot write(long tick) {
            Slot slot = (tick & 1L) == 0 ? even : odd;
            if (slot.tick != tick) {
                slot.tick = tick;
                slot.transferredHu = 0;
                slot.inMask = slot.outMask = slot.unmetDemandMask = 0;
                slot.throttled = slot.overheated = false;
            }
            return slot;
        }

        private void recordFlow(long tick, double hu, int capacity, @Nullable EnumFacing in, @Nullable EnumFacing out) {
            Slot slot = write(tick);
            slot.transferredHu += hu;
            if (in != null) slot.inMask |= 1 << in.getIndex();
            if (out != null) slot.outMask |= 1 << out.getIndex();
            slot.throttled = slot.transferredHu >= capacity * 0.95;
        }

        public double getTransferredHu(long tick) {
            return read(tick).transferredHu;
        }

        public int getInMask(long tick) {
            return read(tick).inMask;
        }

        public int getOutMask(long tick) {
            return read(tick).outMask;
        }

        public int getUnmetDemandMask(long tick) {
            return read(tick).unmetDemandMask;
        }

        public boolean isThrottled(long tick) {
            return read(tick).throttled;
        }

        public boolean isOverheated(long tick) {
            return read(tick).overheated;
        }
    }

    static final class Dispatch {

        private final List<HeatContainerHandler> sources = new ArrayList<>();
        private final IdentityHashMap<HeatContainerHandler, Boolean> queued = new IdentityHashMap<>();
        private final List<HeatNet> locked = new ArrayList<>();
        private final List<Delivery> deliveries = new ArrayList<>();
        private final HeatDispatchPlan plan = new HeatDispatchPlan();
        private CeilingKey[] ceilingPool = new CeilingKey[8];
        private int ceilingCount;
        private TargetGroup[] targetPool = new TargetGroup[8];
        private int targetCount;
        private SourceGroup[] sourcePool = new SourceGroup[8];
        private int sourceCount;
        private ComponentGroup[] componentPool = new ComponentGroup[8];
        private int componentCount;
        private int[] ufParent = new int[16];
        private int[] rootComponentIndex = new int[16];
        private int[] bfsQueue = new int[32];
        private int[] bfsPrevNode = new int[32];
        private Delivery[] bfsPrevEdge = new Delivery[32];
        private Delivery[] ordered = new Delivery[16];
        private Delivery[] sortScratch = new Delivery[16];
        private int orderedCount;
        private int count;
        private long tick;

        private void registerCeiling(Delivery delivery, double ceilingRoom) {
            for (int i = 0; i < ceilingCount; i++) {
                CeilingKey key = ceilingPool[i];
                if (key.target == delivery.ceilingOwner && key.compareTo(delivery) == 0) return;
            }
            if (ceilingCount == ceilingPool.length) {
                ceilingPool = Arrays.copyOf(ceilingPool, ceilingPool.length << 1);
            }
            CeilingKey key = ceilingPool[ceilingCount];
            if (key == null) {
                key = new CeilingKey();
                ceilingPool[ceilingCount] = key;
            }
            key.target = delivery.ceilingOwner;
            key.limitK = delivery.thermalCeilingK;
            key.firstContact = delivery.firstContact;
            key.budget = plan.budget(key, ceilingRoom, null);
            ceilingCount++;
        }

        @Nullable
        private TargetGroup findTargetGroup(IHeatable target) {
            for (int i = 0; i < targetCount; i++) {
                TargetGroup g = targetPool[i];
                if (g.target == target) return g;
            }
            return null;
        }

        private TargetGroup targetGroupFor(IHeatable target, double demandCap) {
            TargetGroup existing = findTargetGroup(target);
            if (existing != null) return existing;
            if (targetCount == targetPool.length) {
                targetPool = Arrays.copyOf(targetPool, targetPool.length << 1);
            }
            TargetGroup g = targetPool[targetCount];
            if (g == null) {
                g = new TargetGroup();
                targetPool[targetCount] = g;
            }
            g.target = target;
            g.index = targetCount;
            g.remainingDemand = demandCap;
            targetCount++;
            return g;
        }

        private SourceGroup sourceGroupFor(Object owner) {
            for (int i = 0; i < sourceCount; i++) {
                SourceGroup g = sourcePool[i];
                if (g.owner == owner) return g;
            }
            if (sourceCount == sourcePool.length) {
                sourcePool = Arrays.copyOf(sourcePool, sourcePool.length << 1);
            }
            SourceGroup g = sourcePool[sourceCount];
            if (g == null) {
                g = new SourceGroup();
                sourcePool[sourceCount] = g;
            }
            g.owner = owner;
            g.index = sourceCount;
            sourceCount++;
            return g;
        }

        private int ufFind(int x) {
            while (ufParent[x] != x) {
                ufParent[x] = ufParent[ufParent[x]];
                x = ufParent[x];
            }
            return x;
        }

        private void ufUnion(int a, int b) {
            int ra = ufFind(a);
            int rb = ufFind(b);
            if (ra != rb) ufParent[rb] = ra;
        }

        private ComponentGroup componentForRoot(int root) {
            int idx = rootComponentIndex[root];
            if (idx >= 0) return componentPool[idx];
            if (componentCount == componentPool.length) {
                componentPool = Arrays.copyOf(componentPool, componentPool.length << 1);
            }
            ComponentGroup comp = componentPool[componentCount];
            if (comp == null) {
                comp = new ComponentGroup();
                componentPool[componentCount] = comp;
            }
            rootComponentIndex[root] = componentCount++;
            return comp;
        }

        Object orderedBufferRef() {
            return ordered;
        }

        Object sortScratchRef() {
            return sortScratch;
        }

        CeilingKey[] ceilingPoolRef() {
            return ceilingPool;
        }

        Object ufParentRef() {
            return ufParent;
        }

        Object componentPoolRef() {
            return componentPool;
        }

        void enqueue(HeatContainerHandler source) {
            if (queued.put(source, Boolean.TRUE) == null) sources.add(source);
        }

        void settle(World world) {
            tick = world.getTotalWorldTime();
            try {
                for (int i = 0; i < sources.size(); i++) {
                    HeatContainerHandler source = sources.get(i);
                    MetaTileEntity machine = source.getMetaTileEntity();
                    if (machine.getWorld() != world || !machine.isValid() ||
                            !world.isBlockLoaded(machine.getPos(), false) || source.outputBudget() <= 0) continue;
                    SensibleHeatLedger sourceLedger = source.getSensibleHeatLedger();
                    double temperature = sourceLedger != null ? sourceLedger.temperatureK() : source.getTemperature();
                    for (EnumFacing side : EnumFacing.VALUES) {
                        if (!source.canOutputHeat(side)) continue;
                        IHeatRegulatorCover cover = source.getRegulator(side);
                        if (cover != null && !cover.isPassAllowed()) continue;
                        TileEntity tile = machine.getNeighbor(side);
                        if (tile == null || tile.isInvalid()) continue;
                        IHeatable next = tile.getCapability(GregtechCapabilities.CAPABILITY_HEAT_CONTAINER,
                                side.getOpposite());
                        if (next instanceof HeatNetHandler pipe) {
                            collect(pipe, source, source.outputBudget(), temperature, cover);
                        } else if (next != null) {
                            offer(source, source.outputBudget(), temperature, cover, null, null, next,
                                    side.getOpposite());
                        }
                    }
                }
                execute();
            } finally {
                clear();
                sources.clear();
                queued.clear();
            }
        }

        long transfer(HeatNetHandler pipe, long amount, int temperature, IHeatRegulatorCover cover, long worldTick) {
            if (pipe.net.isTransferring()) return 0;
            tick = worldTick;
            try {
                collect(pipe, null, amount, temperature, cover);
                return (long) execute();
            } finally {
                clear();
            }
        }

        private void clear() {
            for (int i = 0; i < locked.size(); i++) locked.get(i).endTransfer();
            locked.clear();
            for (int i = 0; i < count; i++) deliveries.get(i).clear();
            Arrays.fill(ordered, 0, orderedCount, null);
            Arrays.fill(sortScratch, 0, orderedCount, null);
            orderedCount = 0;
            for (int i = 0; i < ceilingCount; i++) {
                ceilingPool[i].target = null;
                ceilingPool[i].budget = null;
            }
            ceilingCount = 0;
            for (int i = 0; i < targetCount; i++) targetPool[i].clear();
            targetCount = 0;
            for (int i = 0; i < sourceCount; i++) sourcePool[i].clear();
            sourceCount = 0;
            for (int i = 0; i < componentCount; i++) componentPool[i].clear();
            componentCount = 0;
            Arrays.fill(bfsPrevEdge, null);
            count = 0;
            plan.clear();
        }

        private void collect(HeatNetHandler inlet, HeatContainerHandler source, double amount,
                             double sourceK, IHeatRegulatorCover cover) {
            HeatNet network = inlet.net;
            if (network == null || inlet.facing == null || inlet.conductor.isInvalid()) return;
            if (network.isTransferring() && !locked.contains(network)) return;
            inlet.lastTransferFailure = RecipeFailureCode.NONE;
            inlet.lastTransferOverheatLimit = 0;
            if (source == null && cover != null && !cover.isPassAllowed()) return;
            IHeatRegulatorCover gate = inlet.inletCover();
            if (gate != null && !gate.isPassAllowed()) return;
            if (!network.isTransferring()) {
                network.beginTransfer();
                locked.add(network);
            }
            List<HeatRoutePath> paths = network.getNetData(inlet.conductor.getPos());
            for (int i = 0; i < paths.size(); i++) {
                HeatRoutePath path = paths.get(i);
                if (path.getTargetPipe() == null || path.getTargetPipe().isInvalid()) continue;
                if (inlet.facing == path.getTargetFacing() &&
                        GTUtility.arePosEqual(inlet.conductor.getPos(), path.getTargetPipePos())) continue;
                offer(source, amount, sourceK, cover, inlet, path, null, path.getTargetFacing().getOpposite());
            }
            if (source != null && inlet.lastTransferOverheatLimit > 0) {
                source.getOverheatWarning().record((int) Math.ceil(sourceK), inlet.lastTransferOverheatLimit,
                        tick, true);
            }
        }

        private void offer(HeatContainerHandler source, double amount, double sourceK, IHeatRegulatorCover cover,
                           HeatNetHandler pipe, HeatRoutePath path, @Nullable IHeatable direct, EnumFacing entry) {
            if (count == deliveries.size()) deliveries.add(new Delivery());
            Delivery delivery = deliveries.get(count);
            if (delivery.prepare(this, source, amount, sourceK, cover, pipe, path, direct, entry, tick)) {
                count++;
            } else {
                delivery.clear();
            }
        }

        private void bindNestedCeilings() {
            if (ceilingCount == 0) return;
            for (int i = 0; i < count; i++) {
                Delivery d = deliveries.get(i);
                if (d.route == null || d.receiver == null || !d.hasActiveCeiling) continue;
                for (int c = 0; c < ceilingCount; c++) {
                    CeilingKey key = ceilingPool[c];
                    if (key.target == d.ceilingOwner && key.compareTo(d) >= 0) {
                        d.route.limitBy(key.budget, d.efficiency);
                    }
                }
            }
        }

        private static int compareCommitOrder(Delivery a, Delivery b) {
            int prio = Integer.compare(a.priority.ordinal(), b.priority.ordinal());
            return prio != 0 ? prio : compareCeiling(a.thermalCeilingK, a.firstContact, b);
        }

        private static int compareCeiling(double limitK, boolean firstContact, Delivery other) {
            int temperature = Double.compare(limitK, other.thermalCeilingK);
            // At the same melting point, preheating to the solid boundary precedes regulated melting.
            return temperature != 0 ? temperature : Boolean.compare(other.firstContact, firstContact);
        }

        private void ensureBfsCapacity(int vCount) {
            if (vCount <= bfsQueue.length) return;
            int nextCap = Math.max(vCount, bfsQueue.length << 1);
            bfsQueue = new int[nextCap];
            bfsPrevNode = new int[nextCap];
            bfsPrevEdge = new Delivery[nextCap];
        }

        private void augmentComponent(ComponentGroup comp, boolean useHardCap) {
            int sCount = comp.sourceCount;
            int vCount = sCount + comp.targetCount;
            ensureBfsCapacity(vCount);
            for (int s = 0; s < sCount; s++) {
                SourceGroup rootSource = comp.sources[s];
                while (rootSource.remQuanta > 0) {
                    Arrays.fill(bfsPrevNode, 0, vCount, -1);
                    Arrays.fill(bfsPrevEdge, 0, vCount, null);
                    int head = 0;
                    int tail = 0;
                    bfsPrevNode[s] = s;
                    bfsQueue[tail++] = s;
                    int sinkNode = -1;
                    while (head < tail && sinkNode < 0) {
                        int node = bfsQueue[head++];
                        if (node < sCount) {
                            SourceGroup sg = comp.sources[node];
                            int start = (int) Math.floorMod(tick + sg.localIndex, (long) sg.count);
                            for (int step = 0; step < sg.count; step++) {
                                Delivery e = sg.members[(start + step) % sg.count];
                                if (e.component != comp) continue;
                                long cap = useHardCap ? e.hardCap : e.unitCap;
                                if (e.assignedQuanta >= cap) continue;
                                int tNode = sCount + e.targetGroup.localIndex;
                                if (bfsPrevNode[tNode] >= 0) continue;
                                bfsPrevNode[tNode] = node;
                                bfsPrevEdge[tNode] = e;
                                if (e.targetGroup.remQuanta > 0) {
                                    sinkNode = tNode;
                                    break;
                                }
                                bfsQueue[tail++] = tNode;
                            }
                        } else {
                            TargetGroup tg = comp.targets[node - sCount];
                            int start = (int) Math.floorMod(tick + tg.localIndex, (long) tg.wholeCount);
                            for (int step = 0; step < tg.wholeCount; step++) {
                                Delivery e = tg.wholeMembers[(start + step) % tg.wholeCount];
                                if (e.component != comp || e.assignedQuanta <= e.baseQuanta) continue;
                                int sNode = e.sourceGroup.localIndex;
                                if (bfsPrevNode[sNode] >= 0) continue;
                                bfsPrevNode[sNode] = node;
                                bfsPrevEdge[sNode] = e;
                                bfsQueue[tail++] = sNode;
                            }
                        }
                    }
                    if (sinkNode < 0) break;
                    long delta = Math.min(rootSource.remQuanta, comp.targets[sinkNode - sCount].remQuanta);
                    for (int cur = sinkNode; cur != s; cur = bfsPrevNode[cur]) {
                        Delivery e = bfsPrevEdge[cur];
                        if (bfsPrevNode[cur] < sCount) {
                            long cap = useHardCap ? e.hardCap : e.unitCap;
                            delta = Math.min(delta, cap - e.assignedQuanta);
                        } else {
                            delta = Math.min(delta, e.assignedQuanta - e.baseQuanta);
                        }
                    }
                    for (int cur = sinkNode; cur != s; cur = bfsPrevNode[cur]) {
                        Delivery e = bfsPrevEdge[cur];
                        if (bfsPrevNode[cur] < sCount) {
                            e.assignedQuanta += delta;
                        } else {
                            e.assignedQuanta -= delta;
                        }
                    }
                    rootSource.remQuanta -= delta;
                    rootSource.assignedLoad += delta;
                    TargetGroup sinkTg = comp.targets[sinkNode - sCount];
                    sinkTg.remQuanta -= delta;
                    sinkTg.assignedLoad += delta;
                }
            }
            Arrays.fill(bfsPrevEdge, 0, vCount, null);
        }

        private boolean trySparseSwap(ComponentGroup comp, boolean preserveSource, boolean useHardCap) {
            int sCount = comp.sourceCount;
            int tCount = comp.targetCount;
            int vCount = sCount + tCount;
            ensureBfsCapacity(vCount);
            Arrays.fill(bfsPrevNode, 0, vCount, -1);
            Arrays.fill(bfsPrevEdge, 0, vCount, null);
            int head = 0;
            int tail = 0;
            int sStart = (int) Math.floorMod(tick, (long) sCount);
            for (int k = 0; k < sCount; k++) {
                int sIdx = (sStart + k) % sCount;
                SourceGroup sg = comp.sources[sIdx];
                boolean eligible = preserveSource ? sg.remQuanta > 0 :
                        (sg.remQuanta == 0 && sg.assignedLoad < sg.maxQuanta);
                if (eligible) {
                    bfsPrevNode[sIdx] = sIdx;
                    bfsQueue[tail++] = sIdx;
                }
            }
            int sinkNode = -1;
            while (head < tail && sinkNode < 0) {
                int node = bfsQueue[head++];
                if (node < sCount) {
                    SourceGroup sg = comp.sources[node];
                    int start = (int) Math.floorMod(tick + sg.localIndex, (long) sg.count);
                    for (int step = 0; step < sg.count; step++) {
                        Delivery e = sg.members[(start + step) % sg.count];
                        if (e.component != comp) continue;
                        long cap = useHardCap ? e.hardCap : e.unitCap;
                        if (e.assignedQuanta >= cap) continue;
                        int tNode = sCount + e.targetGroup.localIndex;
                        if (bfsPrevNode[tNode] >= 0) continue;
                        bfsPrevNode[tNode] = node;
                        bfsPrevEdge[tNode] = e;
                        TargetGroup tg = e.targetGroup;
                        boolean goal = preserveSource ? (tg.remQuanta == 0 && tg.assignedLoad < tg.maxQuanta) :
                                tg.remQuanta > 0;
                        if (goal) {
                            sinkNode = tNode;
                            break;
                        }
                        bfsQueue[tail++] = tNode;
                    }
                } else {
                    TargetGroup tg = comp.targets[node - sCount];
                    int start = (int) Math.floorMod(tick + tg.localIndex, (long) tg.wholeCount);
                    for (int step = 0; step < tg.wholeCount; step++) {
                        Delivery e = tg.wholeMembers[(start + step) % tg.wholeCount];
                        long floorBound = useHardCap ? 0L : e.baseQuanta;
                        if (e.component != comp || e.assignedQuanta <= floorBound) continue;
                        int sNode = e.sourceGroup.localIndex;
                        if (bfsPrevNode[sNode] >= 0) continue;
                        bfsPrevNode[sNode] = node;
                        bfsPrevEdge[sNode] = e;
                        bfsQueue[tail++] = sNode;
                    }
                }
            }
            if (sinkNode < 0) {
                Arrays.fill(bfsPrevEdge, 0, vCount, null);
                return false;
            }
            int cur = sinkNode;
            while (bfsPrevNode[cur] != cur) {
                Delivery e = bfsPrevEdge[cur];
                int prev = bfsPrevNode[cur];
                if (prev < sCount) {
                    e.assignedQuanta += 1L;
                } else {
                    e.assignedQuanta -= 1L;
                }
                cur = prev;
            }
            SourceGroup startSg = comp.sources[cur];
            TargetGroup endTg = comp.targets[sinkNode - sCount];
            if (preserveSource) {
                int tStart = (int) Math.floorMod(tick, (long) tCount);
                TargetGroup donorTg = null;
                for (int k = 0; k < tCount; k++) {
                    TargetGroup cand = comp.targets[(tStart + k) % tCount];
                    if (cand.remQuanta > 0) {
                        donorTg = cand;
                        break;
                    }
                }
                if (donorTg != null) donorTg.remQuanta--;
                startSg.remQuanta--;
                startSg.assignedLoad++;
                endTg.assignedLoad++;
            } else {
                SourceGroup donorSg = null;
                for (int k = 0; k < sCount; k++) {
                    SourceGroup cand = comp.sources[(sStart + k) % sCount];
                    if (cand.remQuanta > 0) {
                        donorSg = cand;
                        break;
                    }
                }
                if (donorSg != null) donorSg.remQuanta--;
                startSg.assignedLoad++;
                endTg.remQuanta--;
                endTg.assignedLoad++;
            }
            Arrays.fill(bfsPrevEdge, 0, vCount, null);
            return true;
        }

        private static long gcd(long a, long b) {
            while (b != 0) {
                long t = a % b;
                a = b;
                b = t;
            }
            return a;
        }

        private void relaxSparseResidual(ComponentGroup comp) {
            long unmatchedS = 0;
            for (int s = 0; s < comp.sourceCount; s++) unmatchedS += comp.sources[s].remQuanta;
            long unmatchedT = 0;
            for (int t = 0; t < comp.targetCount; t++) unmatchedT += comp.targets[t].remQuanta;
            if (unmatchedS <= 0 || unmatchedT <= 0) return;
            long sc = Math.max(1L, comp.sourceCount);
            long tc = Math.max(1L, comp.targetCount);
            long period = (sc / gcd(sc, tc)) * tc;
            long cycle = period > 0 ? Math.floorDiv(tick, period) : tick;
            int step = 0;
            while (unmatchedS > 0 && unmatchedT > 0) {
                boolean preferSource = ((cycle + step) & 1L) == 0L;
                boolean progressed = trySparseSwap(comp, preferSource, false) ||
                        trySparseSwap(comp, !preferSource, false) ||
                        trySparseSwap(comp, preferSource, true) ||
                        trySparseSwap(comp, !preferSource, true);
                if (!progressed) break;
                unmatchedS--;
                unmatchedT--;
                step++;
            }
            if (unmatchedS > 0 && unmatchedT > 0) {
                comp.unspentQuanta += Math.min(unmatchedS, unmatchedT);
            }
        }

        private static boolean hasRemainingDemand(ComponentGroup comp) {
            boolean hasSrc = false;
            for (int s = 0; s < comp.sourceCount; s++) {
                if (comp.sources[s].remQuanta > 0) {
                    hasSrc = true;
                    break;
                }
            }
            if (!hasSrc) return false;
            for (int t = 0; t < comp.targetCount; t++) {
                if (comp.targets[t].remQuanta > 0) return true;
            }
            return false;
        }

        private void assignQuantaBeforeSort() {
            for (int i = 0; i < count; i++) {
                Delivery d = deliveries.get(i);
                if (d.route == null) continue;
                double planned = d.route.spentHu();
                if (!(planned > 0)) continue;
                TargetGroup tg = targetGroupFor(d.target, d.targetDemandCap);
                d.targetGroup = tg;
                if (d.wholeSource()) {
                    SourceGroup sg = sourceGroupFor(d.source == null ? d.pipe : d.source);
                    d.sourceGroup = sg;
                    d.plannedSpend = planned;
                    tg.addWhole(d);
                    sg.add(d);
                    tg.totalPlanned += planned;
                    sg.totalPlanned += planned;
                } else {
                    d.assignedSpend = planned;
                }
            }
            if (sourceCount == 0) return;
            int totalNodes = targetCount + sourceCount;
            if (totalNodes > ufParent.length) {
                int nextCap = Math.max(totalNodes, ufParent.length << 1);
                ufParent = new int[nextCap];
                rootComponentIndex = new int[nextCap];
            }
            for (int n = 0; n < totalNodes; n++) {
                ufParent[n] = n;
                rootComponentIndex[n] = -1;
            }
            for (int g = 0; g < targetCount; g++) {
                TargetGroup tg = targetPool[g];
                tg.maxQuanta = tg.totalPlanned > 0 ? (long) Math.ceil(tg.totalPlanned - 1e-9) : 0L;
                for (int m = 0; m < tg.wholeCount; m++) {
                    ufUnion(tg.index, targetCount + tg.wholeMembers[m].sourceGroup.index);
                }
            }
            for (int s = 0; s < sourceCount; s++) {
                SourceGroup sg = sourcePool[s];
                sg.maxQuanta = sg.totalPlanned > 0 ? (long) Math.ceil(sg.totalPlanned - 1e-9) : 0L;
                componentForRoot(ufFind(targetCount + sg.index)).addSource(sg);
            }
            for (int g = 0; g < targetCount; g++) {
                TargetGroup tg = targetPool[g];
                if (tg.wholeCount == 0) continue;
                ComponentGroup comp = componentForRoot(ufFind(tg.index));
                comp.addTarget(tg);
                for (int m = 0; m < tg.wholeCount; m++) {
                    Delivery d = tg.wholeMembers[m];
                    d.component = comp;
                    comp.addMember(d);
                }
            }
            for (int c = 0; c < componentCount; c++) {
                ComponentGroup comp = componentPool[c];
                if (comp.count == 0 || comp.targetCount == 0 || comp.sourceCount == 0) continue;
                // Step 1: Compute exact rotated component marginals (targetQuanta & sourceQuanta).
                for (int t = 0; t < comp.targetCount; t++) {
                    TargetGroup tg = comp.targets[t];
                    double dt = Math.min((double) tg.maxQuanta, tg.totalPlanned);
                    tg.targetQuanta = (long) Math.floor(dt + 1e-9);
                    tg.remFrac = Math.max(0.0, dt - tg.targetQuanta);
                }
                int tStart = (int) Math.floorMod(tick, (long) comp.targetCount);
                double tCarry = 0.0;
                for (int step = 0; step < comp.targetCount; step++) {
                    TargetGroup tg = comp.targets[(tStart + step) % comp.targetCount];
                    tCarry += tg.remFrac;
                    if (tCarry + 1e-9 >= 1.0 && tg.targetQuanta < tg.maxQuanta) {
                        tg.targetQuanta++;
                        tCarry -= 1.0;
                    }
                }
                for (int t = 0; t < comp.targetCount; t++) {
                    comp.targets[t].remQuanta = comp.targets[t].targetQuanta;
                }
                for (int s = 0; s < comp.sourceCount; s++) {
                    SourceGroup sg = comp.sources[s];
                    double ss = Math.min((double) sg.maxQuanta, sg.totalPlanned);
                    sg.sourceQuanta = (long) Math.floor(ss + 1e-9);
                    sg.remFrac = Math.max(0.0, ss - sg.sourceQuanta);
                }
                int sStart = (int) Math.floorMod(tick, (long) comp.sourceCount);
                double sCarry = 0.0;
                for (int step = 0; step < comp.sourceCount; step++) {
                    SourceGroup sg = comp.sources[(sStart + step) % comp.sourceCount];
                    sCarry += sg.remFrac;
                    if (sCarry + 1e-9 >= 1.0 && sg.sourceQuanta < sg.maxQuanta) {
                        sg.sourceQuanta++;
                        sCarry -= 1.0;
                    }
                }
                for (int s = 0; s < comp.sourceCount; s++) {
                    comp.sources[s].remQuanta = comp.sources[s].sourceQuanta;
                }
                // Step 2: Realize (sourceQuanta, targetQuanta) onto component edges via staggered greedy + BFS.
                for (int m = 0; m < comp.count; m++) {
                    Delivery e = comp.members[m];
                    long floorQ = (long) Math.floor(e.plannedSpend + 1e-9);
                    long ceilQ = (long) Math.ceil(e.plannedSpend - 1e-9);
                    long edgeMax = Math.max(ceilQ, Math.min(e.sourceGroup.maxQuanta, e.targetGroup.maxQuanta));
                    long base = Math.min(floorQ, Math.min(edgeMax,
                            Math.min(e.sourceGroup.remQuanta, e.targetGroup.remQuanta)));
                    e.baseQuanta = base;
                    e.assignedQuanta = base;
                    e.unitCap = Math.max(base, Math.min(ceilQ, edgeMax));
                    e.hardCap = Math.max(e.unitCap, edgeMax);
                    e.sourceGroup.remQuanta -= base;
                    e.sourceGroup.assignedLoad += base;
                    e.targetGroup.remQuanta -= base;
                    e.targetGroup.assignedLoad += base;
                }
                for (int stepT = 0; stepT < comp.targetCount; stepT++) {
                    TargetGroup tg = comp.targets[(tStart + stepT) % comp.targetCount];
                    if (tg.remQuanta <= 0 || tg.wholeCount == 0) continue;
                    int eStart = (int) Math.floorMod(tick + tg.localIndex, (long) tg.wholeCount);
                    for (int stepE = 0; stepE < tg.wholeCount && tg.remQuanta > 0; stepE++) {
                        Delivery e = tg.wholeMembers[(eStart + stepE) % tg.wholeCount];
                        long room = Math.min(e.unitCap - e.assignedQuanta,
                                Math.min(e.sourceGroup.remQuanta, tg.remQuanta));
                        if (room > 0) {
                            e.assignedQuanta += room;
                            e.sourceGroup.remQuanta -= room;
                            e.sourceGroup.assignedLoad += room;
                            tg.remQuanta -= room;
                            tg.assignedLoad += room;
                        }
                    }
                }
                if (hasRemainingDemand(comp)) {
                    augmentComponent(comp, false);
                    if (hasRemainingDemand(comp)) augmentComponent(comp, true);
                    if (hasRemainingDemand(comp)) relaxSparseResidual(comp);
                }
                for (int m = 0; m < comp.count; m++) {
                    Delivery e = comp.members[m];
                    e.assignedSpend = e.assignedQuanta;
                }
            }
        }

        private void buildOrderedDeliveries() {
            if (count > ordered.length) {
                int nextCap = Math.max(count, ordered.length << 1);
                ordered = new Delivery[nextCap];
                sortScratch = new Delivery[nextCap];
            }
            orderedCount = 0;
            for (int offset = 0; offset < count; offset++) {
                Delivery delivery = deliveries.get(HeatDispatchPlan.rotatedIndex(tick, offset, count));
                if (delivery.route != null && delivery.route.spentHu() > 0) {
                    ordered[orderedCount++] = delivery;
                }
            }
            boolean alreadySorted = true;
            for (int i = 1; i < orderedCount; i++) {
                if (compareCommitOrder(ordered[i - 1], ordered[i]) > 0) {
                    alreadySorted = false;
                    break;
                }
            }
            if (alreadySorted) return;
            Delivery[] src = ordered;
            Delivery[] dst = sortScratch;
            for (int width = 1; width < orderedCount; width <<= 1) {
                for (int left = 0; left < orderedCount; left += (width << 1)) {
                    int mid = Math.min(left + width, orderedCount);
                    int right = Math.min(left + (width << 1), orderedCount);
                    int l = left;
                    int r = mid;
                    for (int k = left; k < right; k++) {
                        if (l < mid && (r >= right || compareCommitOrder(src[l], src[r]) <= 0)) {
                            dst[k] = src[l++];
                        } else {
                            dst[k] = src[r++];
                        }
                    }
                }
                Delivery[] swap = src;
                src = dst;
                dst = swap;
            }
            if (src != ordered) {
                System.arraycopy(src, 0, ordered, 0, orderedCount);
            }
        }

        private double execute() {
            bindNestedCeilings();
            plan.solve();
            assignQuantaBeforeSort();
            buildOrderedDeliveries();
            double consumed = 0;
            for (int i = 0; i < orderedCount; i++) {
                Delivery delivery = ordered[i];
                double spend = delivery.assignedSpend;
                if (delivery.wholeSource()) {
                    double plannedWhole = spend;
                    double cap = delivery.source == null ? Math.max(0.0, delivery.budget - consumed) :
                            delivery.source.outputBudget();
                    spend = Math.min(spend, Math.floor(cap));
                    double committed = spend > 0 ? delivery.commit(spend, tick) : 0.0;
                    consumed += committed;
                    long shortfall = Math.round(plannedWhole - committed);
                    if (shortfall > 0 && delivery.targetGroup != null) {
                        delivery.targetGroup.unspentQuanta += shortfall;
                    }
                } else if (spend > 0) {
                    consumed += delivery.commit(spend, tick);
                }
            }
            for (int g = 0; g < targetCount; g++) {
                TargetGroup tg = targetPool[g];
                if (tg.unspentQuanta <= 0) continue;
                if (tg.wholeCount >= 2) {
                    int start = (int) Math.floorMod(tick, (long) tg.wholeCount);
                    boolean progressed = true;
                    while (tg.unspentQuanta > 0 && progressed) {
                        progressed = false;
                        for (int step = 0; step < tg.wholeCount && tg.unspentQuanta > 0; step++) {
                            Delivery d = tg.wholeMembers[(start + step) % tg.wholeCount];
                            double cap = d.source == null ? Math.max(0.0, d.budget - consumed) :
                                    d.source.outputBudget();
                            if (cap < 1.0) continue;
                            double committed = d.commit(1.0, tick);
                            if (committed >= 1.0 - 1e-9) {
                                consumed += committed;
                                tg.unspentQuanta--;
                                progressed = true;
                            }
                        }
                    }
                }
                if (tg.unspentQuanta > 0 && tg.wholeCount > 0 && tg.wholeMembers[0].component != null) {
                    tg.wholeMembers[0].component.unspentQuanta += tg.unspentQuanta;
                    tg.unspentQuanta = 0;
                }
            }
            for (int c = 0; c < componentCount; c++) {
                ComponentGroup comp = componentPool[c];
                if (comp.unspentQuanta <= 0 || comp.count < 2) continue;
                int start = (int) Math.floorMod(tick, (long) comp.count);
                boolean progressed = true;
                while (comp.unspentQuanta > 0 && progressed) {
                    progressed = false;
                    for (int step = 0; step < comp.count && comp.unspentQuanta > 0; step++) {
                        Delivery d = comp.members[(start + step) % comp.count];
                        double cap = d.source == null ? Math.max(0.0, d.budget - consumed) :
                                d.source.outputBudget();
                        if (cap < 1.0) continue;
                        double committed = d.commit(1.0, tick);
                        if (committed >= 1.0 - 1e-9) {
                            consumed += committed;
                            comp.unspentQuanta--;
                            progressed = true;
                        }
                    }
                }
            }
            // A legacy capability without a capacity contract can only be probed synchronously.
            for (int i = 0; i < count; i++) {
                Delivery delivery = deliveries.get(HeatDispatchPlan.rotatedIndex(tick, i, count));
                if (delivery.route != null) continue;
                double available = delivery.budget - consumed;
                if (available > 0) consumed += delivery.commit(available, tick);
            }
            recordUnmetDemand();
            return consumed;
        }

        private void recordUnmetDemand() {
            // Replace earlier synchronous results, then OR all routes sharing a face, regardless of source order.
            for (int i = 0; i < count; i++) {
                Delivery d = deliveries.get(i);
                if (d.path == null || d.route == null) continue;
                Telemetry.Slot slot = d.path.getTargetPipe().getHeatTelemetry().write(tick);
                slot.unmetDemandMask &= ~(1 << d.path.getTargetFacing().getIndex());
            }
            for (int i = 0; i < count; i++) {
                Delivery d = deliveries.get(i);
                if (d.path == null || d.route == null) continue;
                // Zero-allocation routes have no group, but another path may have fed this same sink.
                TargetGroup group = d.targetGroup != null ? d.targetGroup : findTargetGroup(d.target);
                if (d.hasUnmetDemand(group)) {
                    Telemetry.Slot slot = d.path.getTargetPipe().getHeatTelemetry().write(tick);
                    slot.unmetDemandMask |= 1 << d.path.getTargetFacing().getIndex();
                }
            }
        }
    }

    static final class CeilingKey {

        Object target;
        double limitK;
        boolean firstContact;
        HeatDispatchPlan.Budget budget;

        int compareTo(Delivery delivery) {
            return Dispatch.compareCeiling(limitK, firstContact, delivery);
        }
    }

    private static final class TargetGroup {

        IHeatable target;
        int index;
        int localIndex;
        double remainingDemand;
        // Telemetry only. Temperature limits apply to the whole receiver, flux quotas to individual inlets.
        double receivedHu;
        final double[] receivedBySide = new double[EnumFacing.VALUES.length];
        double totalPlanned;
        double remFrac;
        long maxQuanta;
        long targetQuanta;
        long remQuanta;
        long assignedLoad;
        Delivery[] wholeMembers = new Delivery[4];
        int wholeCount;
        long unspentQuanta;

        void addWhole(Delivery d) {
            if (wholeCount == wholeMembers.length) {
                wholeMembers = Arrays.copyOf(wholeMembers, wholeMembers.length << 1);
            }
            wholeMembers[wholeCount++] = d;
        }

        void clear() {
            target = null;
            index = 0;
            localIndex = 0;
            remainingDemand = 0;
            receivedHu = 0;
            Arrays.fill(receivedBySide, 0);
            totalPlanned = 0;
            remFrac = 0;
            maxQuanta = 0;
            targetQuanta = 0;
            remQuanta = 0;
            assignedLoad = 0;
            Arrays.fill(wholeMembers, 0, wholeCount, null);
            wholeCount = 0;
            unspentQuanta = 0;
        }
    }

    private static final class SourceGroup {

        Object owner;
        int index;
        int localIndex;
        double totalPlanned;
        double remFrac;
        long maxQuanta;
        long sourceQuanta;
        long remQuanta;
        long assignedLoad;
        Delivery[] members = new Delivery[4];
        int count;

        void add(Delivery d) {
            if (count == members.length) {
                members = Arrays.copyOf(members, members.length << 1);
            }
            members[count++] = d;
        }

        void clear() {
            owner = null;
            index = 0;
            localIndex = 0;
            totalPlanned = 0;
            remFrac = 0;
            maxQuanta = 0;
            sourceQuanta = 0;
            remQuanta = 0;
            assignedLoad = 0;
            Arrays.fill(members, 0, count, null);
            count = 0;
        }
    }

    private static final class ComponentGroup {

        TargetGroup[] targets = new TargetGroup[4];
        int targetCount;
        SourceGroup[] sources = new SourceGroup[4];
        int sourceCount;
        Delivery[] members = new Delivery[4];
        int count;
        long unspentQuanta;

        void addTarget(TargetGroup tg) {
            if (targetCount == targets.length) {
                targets = Arrays.copyOf(targets, targets.length << 1);
            }
            tg.localIndex = targetCount;
            targets[targetCount++] = tg;
        }

        void addSource(SourceGroup sg) {
            if (sourceCount == sources.length) {
                sources = Arrays.copyOf(sources, sources.length << 1);
            }
            sg.localIndex = sourceCount;
            sources[sourceCount++] = sg;
        }

        void addMember(Delivery d) {
            if (count == members.length) {
                members = Arrays.copyOf(members, members.length << 1);
            }
            members[count++] = d;
        }

        void clear() {
            Arrays.fill(targets, 0, targetCount, null);
            targetCount = 0;
            Arrays.fill(sources, 0, sourceCount, null);
            sourceCount = 0;
            Arrays.fill(members, 0, count, null);
            count = 0;
            unspentQuanta = 0;
        }
    }

    private static final class Delivery {

        private HeatContainerHandler source;
        private HeatContainerHandler receiver;
        private EnumFacing receiverSide;
        private IHeatable target;
        private HeatNetHandler pipe;
        private HeatRoutePath path;
        private HeatDispatchPlan.Route route;
        private IHeatRegulatorCover[] covers = new IHeatRegulatorCover[4];
        private double[] coverFactors = new double[4];
        private long[] coverOffers = new long[4];
        private HeatDispatchPlan.Budget[] meters = new HeatDispatchPlan.Budget[4];
        private int coverCount;
        private int limitK;
        private boolean hasActiveCeiling;
        private Object ceilingOwner;
        private boolean firstContact;
        private boolean pcmTransfer;
        private double pcmRoom;
        private ThermalPriority priority;
        private TargetGroup targetGroup;
        private SourceGroup sourceGroup;
        private ComponentGroup component;
        private double targetDemandCap;
        private double telemetryDemand;
        private double telemetryQuota;
        private double plannedSpend;
        private double assignedSpend;
        private long baseQuanta;
        private long assignedQuanta;
        private long unitCap;
        private long hardCap;
        private int warningK;
        private double sourceK;
        private double thermalCeilingK;
        private double efficiency;
        private double budget;

        boolean wholeSource() {
            return source == null || source.getSensibleHeatLedger() == null;
        }

        boolean prepare(Dispatch dispatch, HeatContainerHandler source, double amount, double temperature,
                        IHeatRegulatorCover cover, HeatNetHandler pipe, HeatRoutePath path, @Nullable IHeatable direct,
                        EnumFacing entry, long tick) {
            HeatDispatchPlan plan = dispatch.plan;
            this.source = source;
            this.pipe = pipe;
            this.path = path;
            receiverSide = entry;
            sourceK = temperature;
            warningK = (int) Math.ceil(temperature);
            budget = amount;
            limitK = Integer.MAX_VALUE;
            if (!addCover(cover, 1, amount)) return false;
            efficiency = 1;
            TileEntityHeatConductor overheated = null;
            if (path != null) {
                if (!addCover(pipe.inletCover(), 1, pipe.conductor.remainingTransferHu())) return false;
                if (warningK > pipe.conductor.getNodeData().getMaxTemperature()) overheated = pipe.conductor;
                TileEntityHeatConductor[] segments = path.segments();
                for (int i = 0; i < segments.length; i++) {
                    TileEntityHeatConductor segment = segments[i];
                    if (segment == null || segment.isInvalid()) return false;
                    double local = segment.remainingTransferHu();
                    if (i > 0 && !addCover(path.regulator(i, false), efficiency, local)) return false;
                    if (overheated == null && warningK > segment.getNodeData().getMaxTemperature()) {
                        overheated = segment;
                    }
                    double retained = 1.0 - segment.getNodeData().getHeatLossPerBlock();
                    efficiency *= retained;
                    if (!addCover(path.regulator(i, true), efficiency, local * retained)) return false;
                }
            }
            target = path == null ? direct : path.getHandler();
            if (target == null || target == source || target instanceof HeatNetHandler) return false;
            HeatContainerHandler input = target instanceof HeatContainerHandler handler ? handler : null;
            if (input != null && !input.isInputSide(
                    input.getMetaTileEntity() != null && input.getMetaTileEntity().getWorld() != null ? entry : null)) {
                return false;
            }
            boolean accepting = target.canAcceptHeat();
            if (!accepting && (target.getHeatCapacity() <= 0 || target.getHeatStored() < target.getHeatCapacity())) {
                return false;
            }
            IHeatRegulatorCover receiverCover = input != null && input.getMetaTileEntity() != null ?
                    input.getRegulator(entry) : null;
            if (receiverCover != null && !receiverCover.isPassAllowed()) return false;
            SensibleHeatLedger to = input == null ? null : input.getSensibleHeatLedger();
            boolean pcmReceiver = to != null && to.spec().hasPhaseChange;
            int rating = target.getMaxTemperature();
            if (pcmReceiver && (rating <= 0 || rating > to.spec().maxTemperature)) {
                rating = to.spec().maxTemperature;
            }
            if (overheated != null || (rating > 0 && sourceK > rating)) {
                if (accepting || pcmReceiver) reportOverheat(overheated, rating, receiverCover, tick);
                return false;
            }
            if (!(efficiency > 0 && efficiency <= 1)) return false;
            SensibleHeatLedger from = source == null ? null : source.getSensibleHeatLedger();
            double minStepHu = from == null ? efficiency : 0.0;
            boolean allowed = receiverCover == null ||
                    receiverCover.allowsHeatTarget(target, true, tick, false, minStepHu);
            for (int i = 0; i < coverCount; i++) {
                allowed &= covers[i].allowsHeatTarget(target, false, tick, false, minStepHu);
            }
            if (!accepting || !allowed) return false;
            receiver = to == null ? null : input;
            pcmTransfer = pcmReceiver || (to != null && from != null && from.spec().hasPhaseChange);
            if (pcmTransfer && sourceK <= to.temperatureK()) return false;
            IHeatPriorityProvider provider = target instanceof IHeatPriorityProvider p ? p : null;
            int effectiveLimitK = receiverCover == null ? limitK :
                    Math.min(limitK, receiverCover.getMaxAllowedTargetTempK());
            if (receiver == null && sourceK > effectiveLimitK) {
                reportCeiling(receiverCover, effectiveLimitK, tick);
                return false;
            }
            double maximum = remaining(amount);
            if (maximum <= 0) {
                if (pipe != null && pipe.lastTransferOverheatLimit == 0) {
                    pipe.lastTransferFailure = RecipeFailureCode.PIPE_THROTTLED;
                }
                return false;
            }
            for (int i = 0; i < coverCount; i++) {
                long quota = filter(covers[i], coverOffers[i], warningK, tick, true);
                if (quota == 0 && coverOffers[i] > 0) {
                    covers[i].recordThermalFeedback(tick, ThermalStatus.FLUX_CAPPED);
                    return false;
                }
                meters[i] = plan.budget(covers[i], quota, null);
            }
            if (source == null && provider == null && target.getHeatCapacity() <= 0) return true;
            boolean plateau = false;
            if (from != null && to != null) {
                plateau = from.spec().workingReserveHu > 0 && to.spec().workingReserveHu > 0 &&
                        sourceK == from.spec().maxTemperature && sourceK == to.spec().maxTemperature &&
                        sourceK == to.temperatureK();
                maximum = HeatPhysicsKernel.conductionLimit(from.spec(), from.storedHu(), to.spec(), to.storedHu(),
                        source.getConductance(), plateau ? Math.min(maximum, source.getPlatformRate()) : maximum);
            }
            double demand = receiver == null ? target.getHeatCapacity() - (double) target.getHeatStored() :
                    receiver.inputBudget();
            if (receiver == null && target.getHeatCapacity() <= 0) demand = amount;
            if (provider != null) demand = Math.min(demand, provider.getHeatDemandHu());
            thermalCeilingK = Math.min(sourceK, effectiveLimitK);
            firstContact = pcmTransfer && sourceK <= effectiveLimitK &&
                    ((pcmReceiver && sourceK == to.spec().meltingTemperature) ||
                            (to.spec().workingReserveHu > 0 && sourceK == to.spec().maxTemperature));
            hasActiveCeiling = to != null && (thermalCeilingK < to.spec().maxTemperature || firstContact);
            double ceilingRoom = Double.POSITIVE_INFINITY;
            if (hasActiveCeiling || (to != null && effectiveLimitK == to.spec().maxTemperature)) {
                ceilingRoom = ceilingRoom(to, effectiveLimitK);
            }
            if (!firstContact && effectiveLimitK <= sourceK && (ceilingRoom == 0 || ceilingRoom < minStepHu - 1e-9)) {
                reportCeiling(receiverCover, effectiveLimitK, tick);
                return false;
            }
            double receiverQuota = 0;
            if (receiver != null) {
                double accepted = receiver.receiveHeat(maximum * efficiency, sourceK, limitK, receiverSide, true);
                maximum = Math.min(maximum, accepted / efficiency);
            }
            if (receiverCover != null) {
                receiverQuota = receiver == null ?
                        filter(receiverCover, (long) demand, warningK, tick, true) :
                        receiver.receiveHeat(receiver.inputBudget(), receiver.getMaxTemperature(),
                                Integer.MAX_VALUE, receiverSide, true);
                if (!(receiverQuota > 0)) {
                    if (demand > 0 && filter(receiverCover, 1, warningK, tick, true) == 0) {
                        receiverCover.recordThermalFeedback(tick, ThermalStatus.FLUX_CAPPED);
                    }
                    return false;
                }
            }
            if (!(demand > 0 && maximum > 0 && ceilingRoom > 0)) return false;
            priority = provider == null ? ThermalPriority.PREHEAT_READY : provider.getThermalPriority();
            targetDemandCap = demand;
            // Capture receiver limits before any whole-unit rounding. Source and pipe limits are shortages.
            telemetryDemand = Math.min(demand, ceilingRoom);
            telemetryQuota = receiverCover == null ? Double.POSITIVE_INFINITY : receiverQuota;
            int weight = provider == null ? 1 : provider.getHeatWeight();
            if (weight <= 0) return false;
            route = plan.offer(plan.budget(source == null ? pipe : source, amount, from),
                    plan.budget(target, demand, to), priority, weight, efficiency, maximum);
            if (plateau) route.limitBy(plan.budget(from, source.getPlatformRate(), null), 1);
            if (receiverCover != null) {
                route.limitBy(plan.budget(receiverCover, receiverQuota, null), efficiency);
            }
            if (hasActiveCeiling) {
                ceilingOwner = pcmReceiver ? to : receiver;
                // Pipe loss can magnify the final unit's rounding error when converting back to source HU.
                if (pcmReceiver && !firstContact && effectiveLimitK <= sourceK && ceilingRoom < minStepHu) {
                    ceilingRoom = minStepHu;
                }
                dispatch.registerCeiling(this, ceilingRoom);
            }
            for (int i = 0; i < coverCount; i++) {
                route.limitBy(meters[i], coverFactors[i]);
            }
            if (path != null) {
                double factor = 1;
                boolean includesEntry = false;
                for (TileEntityHeatConductor segment : path.segments()) {
                    includesEntry |= segment == pipe.conductor;
                    route.limitBy(plan.budget(segment, segment.remainingTransferHu(), null), factor);
                    factor *= 1.0 - segment.getNodeData().getHeatLossPerBlock();
                }
                if (!includesEntry) {
                    route.limitBy(plan.budget(pipe.conductor, pipe.conductor.remainingTransferHu(), null), 1);
                }
            }
            return true;
        }

        private boolean hasUnmetDemand(@Nullable TargetGroup group) {
            double received = group == null ? 0 : group.receivedHu;
            double atInlet = group == null ? 0 : group.receivedBySide[receiverSide.getIndex()];
            if (Math.min(telemetryDemand - received, telemetryQuota - atInlet) <= 1e-9) return false;
            // A finite source may have cooled to equilibrium below its original ceiling during settlement.
            if (source == null || receiver == null) return true;
            SensibleHeatLedger from = source.getSensibleHeatLedger();
            SensibleHeatLedger to = receiver.getSensibleHeatLedger();
            if (from == null || to == null) return true;
            double limit = pcmTransfer ? SensibleHeatLedger.minimumHu(to.spec(), from.temperatureK()) :
                    SensibleHeatLedger.maximumHu(to.spec(), from.temperatureK());
            return limit - to.storedHu() > 1e-9;
        }

        private double ceilingRoom(SensibleHeatLedger to, int effectiveLimitK) {
            double ceiling = pcmTransfer ?
                    Math.min(SensibleHeatLedger.minimumHu(to.spec(), sourceK),
                            SensibleHeatLedger.maximumHu(to.spec(), effectiveLimitK)) :
                    SensibleHeatLedger.maximumHu(to.spec(), Math.min(sourceK, effectiveLimitK));
            long capacity = target.getHeatCapacity();
            if (capacity > 0) ceiling = Math.min(ceiling, capacity);
            double stored = to.storedHu();
            if (!pcmTransfer) return Math.max(0.0, ceiling - stored);
            double room = (ceiling - stored) - to.compensationHu();
            if (room <= 0) return 0;
            // A rounded subtraction can leave a positive TwoSum tail even when the high part equals the ceiling.
            double excess = Math.min(stored, room) - (ceiling - Math.max(stored, room));
            return excess > -to.compensationHu() ? Math.nextDown(room) : room;
        }

        private boolean addCover(IHeatRegulatorCover cover, double factor, double local) {
            if (cover == null) return true;
            if (!cover.isPassAllowed()) return false;
            if (coverCount == covers.length) {
                covers = Arrays.copyOf(covers, coverCount * 2);
                meters = Arrays.copyOf(meters, coverCount * 2);
                coverFactors = Arrays.copyOf(coverFactors, coverCount * 2);
                coverOffers = Arrays.copyOf(coverOffers, coverCount * 2);
            }
            limitK = Math.min(limitK, cover.getMaxAllowedTargetTempK());
            covers[coverCount] = cover;
            coverOffers[coverCount] = (long) Math.ceil(local);
            coverFactors[coverCount++] = factor;
            return true;
        }

        private boolean blocksTemperature(IHeatRegulatorCover cover, int effectiveLimitK) {
            int ceilingK = cover.getMaxAllowedTargetTempK();
            return receiver == null ? sourceK > ceilingK : ceilingK == effectiveLimitK;
        }

        private void reportCeiling(@Nullable IHeatRegulatorCover receiverCover, int effectiveLimitK, long tick) {
            if (receiverCover != null && blocksTemperature(receiverCover, effectiveLimitK)) {
                receiverCover.recordThermalFeedback(tick, ThermalStatus.TEMP_CEILING);
            }
            for (int i = 0; i < coverCount; i++) {
                if (blocksTemperature(covers[i], effectiveLimitK) && covers[i].getPassedHuThisTick(tick) == 0) {
                    covers[i].recordThermalFeedback(tick, ThermalStatus.TEMP_CEILING);
                }
            }
        }

        private void reportOverheat(@Nullable TileEntityHeatConductor overheated, int rating,
                                    @Nullable IHeatRegulatorCover receiverCover, long tick) {
            if (overheated != null && overheated.isInvalid()) return;
            for (int i = 0; i < coverCount; i++) {
                covers[i].recordThermalFeedback(tick, ThermalStatus.SOURCE_OVERHEAT);
            }
            if (receiverCover != null) receiverCover.recordThermalFeedback(tick, ThermalStatus.SOURCE_OVERHEAT);
            if (overheated != null) {
                int limit = overheated.getNodeData().getMaxTemperature();
                pipe.reject(warningK, limit, tick);
                overheated.getHeatTelemetry().write(tick).overheated = true;
                overheated.getOverheatWarning().record(warningK, limit, tick, false);
                return;
            }
            if (pipe != null) pipe.reject(warningK, rating, tick);
            if (source != null) source.getOverheatWarning().record(warningK, rating, tick, true);
            if (target instanceof HeatContainerHandler handler) {
                World targetWorld = handler.getMetaTileEntity() == null ? null : handler.getMetaTileEntity().getWorld();
                long targetTick = (pipe == null && targetWorld == null) ? 0L : tick;
                handler.rejectOverheat(warningK, targetTick);
            } else if (target instanceof IThermalEndpoint endpoint && endpoint.getOverheatWarning() != null) {
                endpoint.getOverheatWarning().record(warningK, rating, tick, false);
            }
        }

        private double remaining(double available) {
            if (source != null) available = Math.min(available, source.outputBudget());
            if (path == null) return available;
            available = Math.min(available, pipe.conductor.remainingTransferHu());
            double factor = 1;
            for (TileEntityHeatConductor segment : path.segments()) {
                available = Math.min(available, segment.remainingTransferHu() / factor);
                factor *= 1.0 - segment.getNodeData().getHeatLossPerBlock();
            }
            return available;
        }

        private double recheckPcm(double spend, @Nullable IHeatRegulatorCover inlet, boolean wholeUnits) {
            SensibleHeatLedger to = receiver.getSensibleHeatLedger();
            if (to == null) return 0;
            SensibleHeatLedger from = source == null ? null : source.getSensibleHeatLedger();
            if (from != null) {
                sourceK = from.temperatureK();
                warningK = (int) Math.ceil(sourceK);
                spend = HeatPhysicsKernel.conductionLimit(from.spec(), from.storedHu(), to.spec(), to.storedHu(),
                        source.getConductance(), spend);
            }
            if (sourceK <= to.temperatureK() || sourceK > to.spec().maxTemperature) {
                telemetryDemand = 0;
                return 0;
            }
            for (int i = 0; i < coverCount; i++) {
                limitK = Math.min(limitK, covers[i].getMaxAllowedTargetTempK());
            }
            int effectiveLimitK = inlet == null ? limitK : Math.min(limitK, inlet.getMaxAllowedTargetTempK());
            pcmRoom = ceilingRoom(to, effectiveLimitK);
            // The PCM recheck measures remaining room after earlier commits, not the initial allowance.
            double received = targetGroup == null ? 0 : targetGroup.receivedHu;
            telemetryDemand = Math.min(telemetryDemand, received + pcmRoom);
            // The last whole unit may round up for billing, but never for heat credited to the bed.
            double allowed = wholeUnits && !firstContact ? pcmRoom + 1e-9 : pcmRoom;
            if (spend * efficiency <= allowed) return spend;
            double capped = allowed / efficiency;
            return capped * efficiency > allowed ? Math.nextDown(capped) : capped;
        }

        double commit(double spend, long tick) {
            boolean wholeUnits = wholeSource();
            double minStepHu = wholeUnits ? efficiency : 0.0;
            IHeatRegulatorCover inlet = null;
            if (target instanceof HeatContainerHandler input) {
                if (!input.isInputSide(receiverSide)) return 0;
                if (input.getMetaTileEntity() != null) inlet = input.getRegulator(receiverSide);
                if (inlet != null && (!inlet.isPassAllowed() ||
                        !inlet.allowsHeatTarget(target, true, tick, false, minStepHu))) return 0;
            }
            for (int i = 0; i < coverCount; i++) {
                if (!covers[i].isPassAllowed() ||
                        !covers[i].allowsHeatTarget(target, false, tick, false, minStepHu)) return 0;
            }
            spend = remaining(spend);
            if (targetGroup != null) {
                spend = Math.min(spend, targetGroup.remainingDemand / efficiency);
            }
            if (pcmTransfer) spend = recheckPcm(spend, inlet, wholeUnits);
            for (int i = 0; i < coverCount; i++) {
                double flow = spend * coverFactors[i];
                double credit = meters[i].prepaidHu();
                if (flow <= credit) continue;
                long request = (long) Math.ceil(flow - credit);
                long quota = filter(covers[i], request, warningK, tick, true);
                double allowed = credit + quota;
                if (allowed < flow || (flow - credit) > quota) {
                    spend = allowed / coverFactors[i];
                    while (spend > 0 && (spend * coverFactors[i] > allowed ||
                            (spend * coverFactors[i] - credit) > quota)) {
                        spend = Math.nextDown(spend);
                    }
                }
            }
            if (wholeUnits) {
                spend = Math.floor(spend);
                if (receiver != null && spend >= 1.0) {
                    double maxAccept = receiver.receiveHeat(spend * efficiency, sourceK, limitK, receiverSide, true);
                    if (maxAccept + 1e-9 < spend * efficiency) {
                        spend = Math.floor((maxAccept + 1e-9) / efficiency);
                    }
                }
            }
            if (!(spend > 0)) return 0;
            double offered = spend * efficiency;
            if (pcmTransfer && !firstContact) offered = Math.min(offered, pcmRoom);
            double gain;
            if (receiver != null) {
                gain = Math.min(offered, receiver.receiveHeat(offered, sourceK, limitK, receiverSide, false));
            } else {
                long whole = (long) offered;
                if (whole <= 0) return 0;
                long accepted = target instanceof HeatContainerHandler input ?
                        input.transferHeat(whole, (int) sourceK, receiverSide) :
                        target.transferHeat(whole, (int) sourceK);
                if (accepted < 0 || accepted > whole) {
                    GTLog.logger.error("Heat container {} returned {} HU for a {} HU offer",
                            target.getClass().getName(), accepted, whole);
                }
                gain = Math.min(whole, Math.max(0, accepted));
            }
            if (!(gain > 0)) return 0;
            if (inlet != null) inlet.allowsHeatTarget(target, true, tick, false, minStepHu);
            if (targetGroup != null) {
                targetGroup.remainingDemand = Math.max(0.0, targetGroup.remainingDemand - gain);
                targetGroup.receivedHu += gain;
                targetGroup.receivedBySide[receiverSide.getIndex()] += gain;
            }
            double spent = gain == offered ? spend : Math.min(spend, gain / efficiency);
            if (wholeUnits) spent = Math.min(spend, Math.ceil(spent));
            if (source != null) source.debitOutput(spent);
            for (int i = 0; i < coverCount; i++) {
                double flow = coverFactors[i] == efficiency ? gain : spent * coverFactors[i];
                long charge = meters[i].chargeWholeHu(flow);
                covers[i].commitHeatOffer(charge, flow, warningK, tick);
                covers[i].allowsHeatTarget(target, false, tick, false, minStepHu);
            }
            if (path != null) {
                double factor = 1;
                boolean includesEntry = false;
                TileEntityHeatConductor[] segments = path.segments();
                EnumFacing entryEdge = segments[0] == pipe.conductor ? null :
                        HeatRoutePath.connection(pipe.conductor, segments[0]);
                EnumFacing incoming = segments[0] == pipe.conductor ? pipe.facing :
                        entryEdge == null ? null : entryEdge.getOpposite();
                for (int i = 0; i < segments.length; i++) {
                    TileEntityHeatConductor segment = segments[i];
                    includesEntry |= segment == pipe.conductor;
                    double local = spent * factor;
                    segment.consumeTransferHu(local);
                    HeatConductorProperties properties = segment.getNodeData();
                    EnumFacing outgoing = path.outgoing(i);
                    segment.getHeatTelemetry().recordFlow(tick, local, properties.getHeatTransfer(), incoming, outgoing);
                    incoming = outgoing == null ? null : outgoing.getOpposite();
                    factor *= 1.0 - properties.getHeatLossPerBlock();
                }
                if (!includesEntry) {
                    pipe.conductor.consumeTransferHu(spent);
                    int capacity = pipe.conductor.getNodeData().getHeatTransfer();
                    pipe.conductor.getHeatTelemetry().recordFlow(tick, spent, capacity, pipe.facing, entryEdge);
                }
                pipe.net.recordTransfer(spent, gain);
                pipe.net.reportHeatSource(pipe.conductor.getPos(), warningK);
                pipe.lastTransferFailure = RecipeFailureCode.NONE;
            }
            return spent;
        }

        void clear() {
            source = null;
            receiver = null;
            receiverSide = null;
            target = null;
            pipe = null;
            path = null;
            route = null;
            priority = null;
            targetGroup = null;
            sourceGroup = null;
            component = null;
            targetDemandCap = 0;
            plannedSpend = 0;
            assignedSpend = 0;
            baseQuanta = 0;
            assignedQuanta = 0;
            unitCap = 0;
            hardCap = 0;
            hasActiveCeiling = false;
            ceilingOwner = null;
            firstContact = false;
            pcmTransfer = false;
            Arrays.fill(covers, 0, coverCount, null);
            Arrays.fill(meters, 0, coverCount, null);
            coverCount = 0;
        }
    }

    @Override
    public int getLastTransferOverheatLimit() {
        return lastTransferOverheatLimit;
    }

    public OverheatWarning getOverheatWarning() {
        return overheatWarning;
    }

    @NotNull
    public RecipeFailureCode getLastTransferFailure() {
        return lastTransferFailure;
    }

    /** 管道不储能，所以恒为 0。 */
    @Override
    public long getHeatStored() {
        return 0;
    }

    /** 管道不储能，所以恒为 0（吞吐看材料属性，见 {@link #transferHeat}）。 */
    @Override
    public long getHeatCapacity() {
        return 0;
    }

    @Override
    public int getTemperature() {
        return net != null ? net.getNetworkTemperature() : conductor.getTemperature();
    }

    @Override
    public void setTemperature(int temperature) {
        // 管道温度由网络广播决定，这里只是让外部能够沿路径写入
        conductor.setTemperature(temperature);
    }

    @Override
    public int getMaxTemperature() {
        return conductor.getNodeData().getMaxTemperature();
    }

    @Override
    public void setMaxTemperature(int maxTemperature) {
        // 管道最大温度由材料决定，不能被外部设置
        GTLog.logger.warn(
                "Do not use setMaxTemperature() on HeatNetHandler! Pipe max temperature is determined by its material.");
    }

    @Override
    public boolean canAcceptHeat() {
        // 这里不能返回 temperature < maxTemperature —— 管道温度等于网络温度，
        // 一旦网络温度被热源顶到材料上限，管道就会开始拒收，热源 20 tick 后过期、
        // 网络降温、又能收热，形成周期性的"断续供热"。
        return true;
    }

    @Override
    public boolean canOutputHeat() {
        return true;
    }

    @Override
    public long changeHeat(long heatToAdd) {
        // 往管道里"存"热量没有意义，热量必须直接交给端点
        GTLog.logger.warn(
                "Do not use changeHeat() for heat conductors directly! Use transferHeat() for heat transfer between blocks.");
        return 0;
    }

    @Override
    public long getInputPerSec() {
        return net != null ? net.getLastHeatInputPerSec() : 0L;
    }

    @Override
    public long getOutputPerSec() {
        return net != null ? net.getLastHeatOutputPerSec() : 0L;
    }
}
