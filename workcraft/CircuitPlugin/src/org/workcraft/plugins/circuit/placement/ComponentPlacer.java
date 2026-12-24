package org.workcraft.plugins.circuit.placement;

import org.workcraft.dom.visual.TransformHelper;
import org.workcraft.dom.visual.VisualComponent;
import org.workcraft.dom.visual.VisualNode;
import org.workcraft.plugins.circuit.CircuitLayoutSettings;
import org.workcraft.plugins.circuit.VisualCircuit;
import org.workcraft.plugins.circuit.VisualCircuitComponent;
import org.workcraft.plugins.circuit.VisualContact;
import org.workcraft.plugins.circuit.VisualReplicaContact;
import org.workcraft.plugins.circuit.utils.CircuitUtils;
import org.workcraft.utils.Hierarchy;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Places components in layers, from input ports to output ports. Components of a layer are ordered and aligned by
 * their connections. The space between layers and components depends on the number of wires that need it. Joints must
 * be dissolved first.
 */
public class ComponentPlacer {

    private static final int SWEEP_COUNT = 24;
    private static final double BASIC_GATE_OFFSET = 2.5;
    private static final double BASIC_GATE_SPACING = 1.0;
    private static final double REPLICA_OFFSET = 0.5;
    /** Two routing steps for each wire between layers, so that wires do not run close to each other. */
    private static final double LAYER_WIRE_SPACING = 1.0;
    private static final double COMPONENT_WIRE_SPACING = 0.5;

    /** A wire of the driver pin, given by its block and offset. */
    private record Net(ComponentBlock block, double offset) {
    }

    /** The vertical part of a net between two layers. */
    private record Span(double top, double bottom) {

        Span join(Span other) {
            return new Span(Math.min(top, other.top), Math.max(bottom, other.bottom));
        }
    }

    private record Wire(boolean isDriving, double offset, ComponentBlock otherBlock, double otherOffset) {

        double getOtherY() {
            return otherBlock.getY() + otherOffset;
        }

        double getWantedY() {
            return getOtherY() - offset;
        }
    }

    private final VisualCircuit circuit;
    private final Map<VisualComponent, ComponentBlock> componentToBlock = new LinkedHashMap<>();
    private final Map<ComponentBlock, List<Wire>> blockToWires = new LinkedHashMap<>();
    private final List<List<ComponentBlock>> layers = new ArrayList<>();
    private final Map<ComponentBlock, Double> wireSpaces = new HashMap<>();

    public ComponentPlacer(VisualCircuit circuit) {
        this.circuit = circuit;
    }

    public void place() {
        createBlocks();
        addReplicas();
        createWires();
        createLayers();
        if (isTallerThanWide()) {
            deepenLayers();
        }
        alignBlocks();
        reserveWireSpaces();
        alignBlocks();
        closeEmptyBands();
        placeLayers();
    }

    private void createBlocks() {
        Map<VisualCircuitComponent, Map<VisualContact, VisualCircuitComponent>> basicGates = new LinkedHashMap<>();
        Set<VisualCircuitComponent> components = new LinkedHashSet<>(
                Hierarchy.getDescendantsOfType(circuit.getRoot(), VisualCircuitComponent.class));

        for (VisualCircuitComponent component : List.copyOf(components)) {
            VisualContact drivenPin = getOnlyDrivenPinOrNull(component);
            if ((drivenPin != null) && (drivenPin.getParent() instanceof VisualCircuitComponent drivenComponent)
                    && !isBasicGate(drivenComponent)) {

                basicGates.computeIfAbsent(drivenComponent, key -> new LinkedHashMap<>()).put(drivenPin, component);
                components.remove(component);
            }
        }
        for (VisualContact port : circuit.getVisualPorts()) {
            componentToBlock.put(port, new ComponentBlock(port));
        }
        for (VisualCircuitComponent component : components) {
            ComponentBlock block = new ComponentBlock(component);
            componentToBlock.put(component, block);
            addBasicGates(block, basicGates.getOrDefault(component, Map.of()));
        }
    }

    private void addReplicas() {
        for (VisualReplicaContact replica : circuit.getVisualReplicaContacts()) {
            double width = replica.getBoundingBoxInLocalSpace().getWidth() + REPLICA_OFFSET;
            for (VisualNode node : circuit.getPostset(replica)) {
                if (node instanceof VisualContact contact) {
                    getBlock(contact).addReplica(contact, width);
                }
            }
        }
    }

    private VisualContact getOnlyDrivenPinOrNull(VisualCircuitComponent component) {
        if (isBasicGate(component)) {
            List<VisualContact> drivenContacts = getWiredContacts(component.getFirstVisualOutput());
            if (drivenContacts.size() == 1) {
                return drivenContacts.getFirst();
            }
        }
        return null;
    }

    private List<VisualContact> getWiredContacts(VisualContact driver) {
        // Connections through replicas have no wire, so the components can be far apart
        return CircuitUtils.findDriven(circuit, driver, false).stream()
                .filter(driven -> circuit.getConnection(driver, driven) != null)
                .toList();
    }

    private static boolean isBasicGate(VisualCircuitComponent component) {
        return (component.getVisualOutputs().size() == 1) && (component.getVisualInputs().size() < 2);
    }

    private void addBasicGates(ComponentBlock block, Map<VisualContact, VisualCircuitComponent> pinToGate) {
        List<VisualContact> pins = new ArrayList<>(pinToGate.keySet());
        pins.sort(Comparator.comparingDouble(VisualContact::getY));
        double[] positions = new double[pins.size()];
        double[] distances = new double[pins.size()];
        for (int i = 0; i < pins.size(); i++) {
            positions[i] = pins.get(i).getY();
            distances[i] = (i == 0) ? 0.0 : getDistance(ComponentBlock.getBounds(pinToGate.get(pins.get(i - 1))),
                    ComponentBlock.getBounds(pinToGate.get(pins.get(i))), BASIC_GATE_SPACING);
        }
        spread(positions, distances);
        for (int i = 0; i < pins.size(); i++) {
            double x = pins.get(i).getX() - BASIC_GATE_OFFSET;
            VisualCircuitComponent gate = pinToGate.get(pins.get(i));
            block.addComponent(gate, new Point2D.Double(x, positions[i]));
            componentToBlock.put(gate, block);
        }
    }

    private void createWires() {
        for (ComponentBlock block : getBlocks()) {
            blockToWires.put(block, new ArrayList<>());
        }
        for (VisualContact driver : circuit.getVisualDrivers()) {
            ComponentBlock driverBlock = getBlock(driver);
            double driverOffset = driverBlock.getContactOffset(driver).getY();
            for (VisualContact driven : getWiredContacts(driver)) {
                ComponentBlock drivenBlock = getBlock(driven);
                if (driverBlock != drivenBlock) {
                    double drivenOffset = drivenBlock.getContactOffset(driven).getY();
                    blockToWires.get(driverBlock).add(new Wire(true, driverOffset, drivenBlock, drivenOffset));
                    blockToWires.get(drivenBlock).add(new Wire(false, drivenOffset, driverBlock, driverOffset));
                }
            }
        }
    }

    private ComponentBlock getBlock(VisualContact contact) {
        return componentToBlock.get(contact.isPort() ? contact : (VisualComponent) contact.getParent());
    }

    private Set<ComponentBlock> getBlocks() {
        return new LinkedHashSet<>(componentToBlock.values());
    }

    private void createLayers() {
        Set<ComponentBlock> remainingBlocks = getBlocks();
        List<ComponentBlock> outputPorts = new ArrayList<>();
        List<ComponentBlock> layer = new ArrayList<>();
        for (ComponentBlock block : getBlocks()) {
            if (block.getMainComponent() instanceof VisualContact port) {
                (port.isInput() ? layer : outputPorts).add(block);
                remainingBlocks.remove(block);
            }
        }
        addLayer(layer);
        // Start with the blocks driven by input ports and those without drivers
        Set<ComponentBlock> nextLayer = new LinkedHashSet<>(remainingBlocks);
        nextLayer.removeAll(getDrivenBlocks(getBlocks()));
        nextLayer.addAll(getDrivenBlocks(layer));
        while (!remainingBlocks.isEmpty()) {
            nextLayer.retainAll(remainingBlocks);
            if (nextLayer.isEmpty()) {
                // The remaining blocks are in loops not reachable from the previous layers
                nextLayer.add(remainingBlocks.iterator().next());
            }
            remainingBlocks.removeAll(nextLayer);
            layer = new ArrayList<>(nextLayer);
            addLayer(layer);
            nextLayer = getDrivenBlocks(layer);
        }
        addLayer(outputPorts);
    }

    private boolean isTallerThanWide() {
        double width = 0.0;
        double height = 0.0;
        for (List<ComponentBlock> layer : layers) {
            width += CircuitLayoutSettings.getSpacingHorizontal() + layer.stream()
                    .mapToDouble(block -> block.getBounds().getWidth())
                    .max().orElse(0.0);

            height = Math.max(height, layer.stream()
                    .mapToDouble(block -> block.getBounds().getHeight() + CircuitLayoutSettings.getSpacingVertical())
                    .sum());
        }
        return height > width;
    }

    /**
     * Places the blocks by their longest distance from the input ports instead of the shortest one. Blocks that drive
     * each other are then in different layers, so there are more layers with fewer blocks.
     */
    private void deepenLayers() {
        Map<ComponentBlock, Integer> layerIndices = getLayerIndices();
        Map<ComponentBlock, Integer> depths = new HashMap<>();
        SortedMap<Integer, List<ComponentBlock>> depthToLayer = new TreeMap<>();
        for (List<ComponentBlock> layer : layers) {
            for (ComponentBlock block : layer) {
                if (!isPort(block)) {
                    int depth = getDepth(block, layerIndices, depths);
                    depthToLayer.computeIfAbsent(depth, key -> new ArrayList<>()).add(block);
                }
            }
        }
        int firstIndex = isPortLayer(layers.getFirst()) ? 1 : 0;
        int lastIndex = isPortLayer(layers.getLast()) ? layers.size() - 1 : layers.size();
        List<List<ComponentBlock>> componentLayers = layers.subList(firstIndex, Math.max(firstIndex, lastIndex));
        componentLayers.clear();
        componentLayers.addAll(depthToLayer.values());
    }

    private Map<ComponentBlock, Integer> getLayerIndices() {
        Map<ComponentBlock, Integer> layerIndices = new HashMap<>();
        for (int i = 0; i < layers.size(); i++) {
            for (ComponentBlock block : layers.get(i)) {
                layerIndices.put(block, i);
            }
        }
        return layerIndices;
    }

    private int getDepth(ComponentBlock block, Map<ComponentBlock, Integer> layerIndices,
            Map<ComponentBlock, Integer> depths) {

        if (!depths.containsKey(block)) {
            // This value is used if the block is reached again in a loop
            depths.put(block, 0);
            int depth = 1;
            for (Wire wire : blockToWires.get(block)) {
                ComponentBlock otherBlock = wire.otherBlock();
                // Wires from the next layers are feedback
                if (!wire.isDriving() && !isPort(otherBlock)
                        && (layerIndices.get(otherBlock) <= layerIndices.get(block))) {

                    depth = Math.max(depth, getDepth(otherBlock, layerIndices, depths) + 1);
                }
            }
            depths.put(block, depth);
        }
        return depths.get(block);
    }

    private Set<ComponentBlock> getDrivenBlocks(Collection<ComponentBlock> blocks) {
        return blocks.stream()
                .flatMap(block -> blockToWires.get(block).stream())
                .filter(Wire::isDriving)
                .map(Wire::otherBlock)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private void addLayer(List<ComponentBlock> layer) {
        if (!layer.isEmpty()) {
            layers.add(layer);
        }
    }

    private void alignBlocks() {
        layers.forEach(this::spreadLayer);
        for (int sweep = 0; sweep < SWEEP_COUNT; sweep++) {
            List<List<ComponentBlock>> sweepLayers = sweep % 2 == 0 ? layers : layers.reversed();
            sweepLayers.forEach(this::alignLayer);
        }
    }

    private void alignLayer(List<ComponentBlock> layer) {
        for (ComponentBlock block : layer) {
            double[] wirePositions = blockToWires.get(block).stream()
                    .mapToDouble(Wire::getWantedY)
                    .sorted()
                    .toArray();

            if (wirePositions.length > 0) {
                // Unlike the average, the median makes one of the wires straight
                block.setY(wirePositions[wirePositions.length / 2]);
            }
        }
        layer.sort(Comparator.comparingDouble(ComponentBlock::getY));
        swapCrossedNeighbours(layer);
        spreadLayer(layer);
    }

    private void swapCrossedNeighbours(List<ComponentBlock> layer) {
        boolean progress = true;
        while (progress) {
            progress = false;
            for (int i = 1; i < layer.size(); i++) {
                ComponentBlock upper = layer.get(i - 1);
                ComponentBlock lower = layer.get(i);
                if (getCrossingCount(lower, upper) < getCrossingCount(upper, lower)) {
                    Collections.swap(layer, i - 1, i);
                    progress = true;
                }
            }
        }
    }

    /**
     * Returns the number of crossings between the wires of two blocks on their left and right, if one is above another.
     */
    private long getCrossingCount(ComponentBlock upper, ComponentBlock lower) {
        return blockToWires.get(upper).stream()
                .mapToLong(upperWire -> blockToWires.get(lower).stream()
                        .filter(lowerWire -> (lowerWire.isDriving() == upperWire.isDriving())
                                && (lowerWire.getOtherY() < upperWire.getOtherY()))
                        .count())
                .sum();
    }

    private void spreadLayer(List<ComponentBlock> layer) {
        double[] positions = new double[layer.size()];
        double[] distances = new double[layer.size()];
        for (int i = 0; i < layer.size(); i++) {
            positions[i] = layer.get(i).getY();
            distances[i] = (i == 0) ? 0.0 : getDistance(layer.get(i - 1).getBounds(), layer.get(i).getBounds(),
                    CircuitLayoutSettings.getSpacingVertical() + wireSpaces.getOrDefault(layer.get(i), 0.0));
        }
        spread(positions, distances);
        for (int i = 0; i < layer.size(); i++) {
            // Unlike components, ports have only one pin, so they can be exactly level with the other end of the wire
            layer.get(i).setY(isPort(layer.get(i)) ? positions[i] : TransformHelper.snapP5(positions[i]));
        }
    }

    /**
     * Reserves space above the blocks for the wires that go through their layer. The vertical spacing has space for
     * one of them.
     */
    private void reserveWireSpaces() {
        Map<ComponentBlock, Integer> layerIndices = getLayerIndices();
        Map<ComponentBlock, Set<Net>> blockToNetsAbove = new HashMap<>();
        for (ComponentBlock block : getBlocks()) {
            for (Wire wire : blockToWires.get(block)) {
                if (wire.isDriving()) {
                    int driverIndex = layerIndices.get(block);
                    int drivenIndex = layerIndices.get(wire.otherBlock());
                    int firstIndex = Math.min(driverIndex + 1, drivenIndex);
                    int lastIndex = Math.max(driverIndex, drivenIndex - 1);
                    for (List<ComponentBlock> layer : layers.subList(firstIndex, lastIndex + 1)) {
                        getNearestGap(layer, wire.getOtherY()).ifPresent(lower -> blockToNetsAbove
                                .computeIfAbsent(lower, key -> new HashSet<>())
                                .add(new Net(block, wire.offset())));
                    }
                }
            }
        }
        blockToNetsAbove.forEach((block, nets) -> wireSpaces.put(block, COMPONENT_WIRE_SPACING * (nets.size() - 1)));
    }

    /**
     * Returns the block below the gap where a wire to the given position goes through the layer, unless it goes below
     * all of them.
     */
    private Optional<ComponentBlock> getNearestGap(List<ComponentBlock> layer, double position) {
        return layer.stream()
                .filter(block -> position < block.getY() + block.getBounds().getCenterY())
                .findFirst();
    }

    /**
     * Brings together the parts of the circuit that are not connected, as nothing else keeps them close.
     */
    private void closeEmptyBands() {
        List<ComponentBlock> blocks = new ArrayList<>(getBlocks());
        blocks.sort(Comparator.comparingDouble(this::getTop));
        double bottom = Double.NEGATIVE_INFINITY;
        double shift = 0.0;
        Map<ComponentBlock, Double> positions = new HashMap<>();
        for (ComponentBlock block : blocks) {
            double gap = getTop(block) - bottom - CircuitLayoutSettings.getSpacingVertical();
            if ((gap > 0.0) && (gap < Double.POSITIVE_INFINITY)) {
                shift += Math.floor(gap);
            }
            bottom = Math.max(bottom, getBottom(block));
            positions.put(block, block.getY() - shift);
        }
        positions.forEach(ComponentBlock::setY);
    }

    /**
     * The top of the block and its wires. A wire going down is counted for the block at its other end.
     */
    private double getTop(ComponentBlock block) {
        return Math.min(block.getY() + block.getBounds().getMinY(), blockToWires.get(block).stream()
                .mapToDouble(Wire::getOtherY)
                .min().orElse(Double.POSITIVE_INFINITY));
    }

    private double getBottom(ComponentBlock block) {
        return block.getY() + block.getBounds().getMaxY();
    }

    private void placeLayers() {
        double top = getBlocks().stream().mapToDouble(this::getTop).min().orElse(0.0);
        double bottom = getBlocks().stream().mapToDouble(this::getBottom).max().orElse(0.0);
        double centre = TransformHelper.snapP5((top + bottom) / 2.0);
        getBlocks().forEach(block -> block.setY(block.getY() - centre));
        double x = 0.0;
        for (int i = 0; i < layers.size(); i++) {
            List<ComponentBlock> layer = layers.get(i);
            if (i > 0) {
                x += getSpaceBefore(i);
            }
            double left = layer.stream().mapToDouble(block -> -block.getBounds().getMinX()).max().orElse(0.0);
            double right = layer.stream().mapToDouble(block -> block.getBounds().getMaxX()).max().orElse(0.0);
            for (ComponentBlock block : layer) {
                block.placeComponents(x + left);
            }
            x += left + right;
        }
    }

    private double getSpaceBefore(int layerIndex) {
        boolean isNextToPorts = isPortLayer(layers.get(layerIndex - 1)) || isPortLayer(layers.get(layerIndex));
        double minSpace = (isNextToPorts ? 0.5 : 1.0) * CircuitLayoutSettings.getSpacingHorizontal();
        return Math.max(minSpace, LAYER_WIRE_SPACING * (getSideBySideCount(getSpansBefore(layerIndex)) + 1));
    }

    /**
     * Returns the vertical parts of the nets before the layer, as wires go up or down next to the pin they drive.
     */
    private Collection<Span> getSpansBefore(int layerIndex) {
        Map<ComponentBlock, Integer> layerIndices = getLayerIndices();
        Map<Net, Span> netToSpan = new HashMap<>();
        for (ComponentBlock block : getBlocks()) {
            for (Wire wire : blockToWires.get(block)) {
                if (wire.isDriving() && (layerIndices.get(wire.otherBlock()) == layerIndex)) {
                    double y = block.getY() + wire.offset();
                    Span span = new Span(Math.min(y, wire.getOtherY()), Math.max(y, wire.getOtherY()));
                    netToSpan.merge(new Net(block, wire.offset()), span, Span::join);
                }
            }
        }
        return netToSpan.values();
    }

    private static long getSideBySideCount(Collection<Span> spans) {
        return spans.stream()
                .mapToLong(span -> spans.stream()
                        .filter(other -> (other.top() <= span.top()) && (span.top() <= other.bottom()))
                        .count())
                .max().orElse(0);
    }

    private static boolean isPortLayer(List<ComponentBlock> layer) {
        return isPort(layer.getFirst());
    }

    private static boolean isPort(ComponentBlock block) {
        return block.getMainComponent() instanceof VisualContact;
    }

    private static double getDistance(Rectangle2D upper, Rectangle2D lower, double spacing) {
        return TransformHelper.snapP5(upper.getMaxY() - lower.getMinY() + spacing + 0.25);
    }

    /**
     * Moves the positions as little as possible to keep their order and the given distance from the previous one.
     * One position of each group that is too close stays exactly where it was, so its wire is straight.
     */
    static void spread(double[] positions, double[] distances) {
        int count = positions.length;
        double[] shifts = new double[count];
        double[] sums = new double[count];
        int[] sizes = new int[count];
        int groupCount = 0;
        double shift = 0.0;
        for (int i = 0; i < count; i++) {
            shift += distances[i];
            shifts[i] = shift;
            sums[groupCount] = positions[i] - shift;
            sizes[groupCount] = 1;
            groupCount++;
            while ((groupCount > 1) && (sums[groupCount - 2] / sizes[groupCount - 2]
                    > sums[groupCount - 1] / sizes[groupCount - 1])) {

                groupCount--;
                sums[groupCount - 1] += sums[groupCount];
                sizes[groupCount - 1] += sizes[groupCount];
            }
        }
        int index = 0;
        double start = Double.NEGATIVE_INFINITY;
        for (int group = 0; group < groupCount; group++) {
            double average = sums[group] / sizes[group];
            double nearestStart = IntStream.range(index, index + sizes[group])
                    .mapToObj(i -> positions[i] - shifts[i])
                    .min(Comparator.comparingDouble(value -> Math.abs(value - average)))
                    .orElse(average);

            start = Math.max(start, nearestStart);
            for (int i = 0; i < sizes[group]; i++) {
                positions[index] = start + shifts[index];
                index++;
            }
        }
    }

}
