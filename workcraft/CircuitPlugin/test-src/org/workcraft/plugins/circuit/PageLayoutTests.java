package org.workcraft.plugins.circuit;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.math.CommentNode;
import org.workcraft.dom.visual.BoundingBoxHelper;
import org.workcraft.dom.visual.VisualComment;
import org.workcraft.dom.visual.VisualComponent;
import org.workcraft.dom.visual.VisualGroup;
import org.workcraft.dom.visual.VisualNode;
import org.workcraft.dom.visual.VisualPage;
import org.workcraft.dom.visual.VisualTransformableNode;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.plugins.circuit.commands.CircuitLayoutCommand;
import org.workcraft.utils.Hierarchy;
import org.workcraft.utils.ModelUtils;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

class PageLayoutTests {

    private final VisualCircuit circuit = new VisualCircuit(new Circuit());

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    @Test
    void framesOfConnectedPagesDoNotOverlapTest() throws InvalidConnectionException {
        List<VisualFunctionComponent> components = createChain(6);
        VisualPage page1 = createPage(components.get(0), components.get(2));
        VisualPage page2 = createPage(components.get(1), components.get(4));
        layout();
        Assertions.assertFalse(getFrame(page1).intersects(getFrame(page2)));
        assertOnlyOwnComponents(page1);
        assertOnlyOwnComponents(page2);
    }

    @Test
    void framesOfConnectedGroupsDoNotOverlapTest() throws InvalidConnectionException {
        List<VisualFunctionComponent> components = createChain(4);
        VisualGroup group1 = createGroup(components.get(0), components.get(2));
        VisualGroup group2 = createGroup(components.get(1), components.get(3));
        layout();
        Assertions.assertFalse(getFrame(group1).intersects(getFrame(group2)));
    }

    @Test
    void nestedPageHasOnlyOwnComponentsTest() throws InvalidConnectionException {
        List<VisualFunctionComponent> components = createChain(6);
        VisualPage innerPage = createPage(components.get(1), components.get(3));
        VisualPage outerPage = createPage(components.get(0), components.get(2), innerPage);
        layout();
        assertOnlyOwnComponents(innerPage);
        assertOnlyOwnComponents(outerPage);
        Assertions.assertTrue(getFrame(outerPage).contains(getFrame(innerPage)));
    }

    @Test
    void framesFollowNestedPagesWhenDrawnTest() {
        VisualPage page = createPage(createPage(createPage(createPage(createComponent()))));
        VisualGroup group = createGroup(createPage(createPage(createPage(createComponent()))));
        ModelUtils.refreshBoundingBox(circuit);
        for (VisualFunctionComponent movedComponent : circuit.getVisualFunctionComponents()) {
            movedComponent.setPosition(new Point2D.Double(50.0, 50.0));
        }
        ModelUtils.refreshBoundingBox(circuit);
        Rectangle2D pageFrame = getFrame(page);
        Rectangle2D groupFrame = getFrame(group);
        ModelUtils.refreshBoundingBox(circuit);
        Assertions.assertEquals(getFrame(page), pageFrame);
        Assertions.assertEquals(getFrame(group), groupFrame);
    }

    @Test
    void basicGateStaysInItsPageTest() throws InvalidConnectionException {
        VisualFunctionComponent gate = createComponent();
        VisualFunctionComponent component = createComponent();
        component.createContact(Contact.IOType.INPUT);
        circuit.connect(gate.getFirstVisualOutput(), component.getFirstVisualInput());
        VisualPage page = createPage(component);
        layout();
        Assertions.assertFalse(getFrame(page).intersects(gate.getBoundingBox()));
    }

    @Test
    void replicasInAndOutOfPageHaveSpaceTest() throws InvalidConnectionException {
        VisualContact driver = circuit.getOrCreatePort("in", Contact.IOType.INPUT);
        VisualFunctionComponent component = createComponent();
        VisualFunctionComponent pageComponent = createComponent();
        for (VisualFunctionComponent drivenComponent : List.of(component, pageComponent)) {
            VisualReplicaContact replica = circuit.createVisualReplica(driver, VisualReplicaContact.class, circuit.getRoot());
            circuit.connect(replica, drivenComponent.getFirstVisualInput());
        }
        VisualPage page = createPage(pageComponent);
        layout();
        assertOnlyOwnComponents(page);
        for (VisualReplicaContact replica : circuit.getVisualReplicaContacts()) {
            Assertions.assertFalse(replica.getBoundingBox().intersects(getFrame(component)));
            Assertions.assertFalse(replica.getBoundingBox().intersects(getFrame(pageComponent)));
        }
    }

    @Test
    void emptyPageIsNotPlacedTest() {
        createComponent();
        VisualPage page = createPage(createComment(0.0, 50.0));
        Assertions.assertDoesNotThrow(this::layout);
        Assertions.assertFalse(getFrame(page).isEmpty());
    }

    @Test
    void fewPagesAreInRowTest() throws InvalidConnectionException {
        List<VisualPage> pages = createPages(3, 1, 1);
        layout();
        Assertions.assertTrue(getFrame(pages.get(0)).getMaxX() < getFrame(pages.get(1)).getMinX());
    }

    @Test
    void manyPagesAreStackedTest() throws InvalidConnectionException {
        List<VisualPage> pages = createPages(1, 6, 6, 6, 6, 6, 6);
        layout();
        Rectangle2D area = pages.stream().map(this::getFrame).reduce(BoundingBoxHelper::union).orElseThrow();
        Assertions.assertTrue(area.getWidth() < 3.0 * area.getHeight());
        for (VisualPage page : pages) {
            assertOnlyOwnComponents(page);
        }
    }

    @Test
    void widestPagesAreStackedFirstTest() throws InvalidConnectionException {
        List<VisualPage> pages = createPages(4, 2, 6, 6);
        layout();
        double right = getFrame(pages.get(0)).getMaxX();
        Assertions.assertTrue(right < getFrame(pages.get(1)).getMinX());
        Assertions.assertTrue(right < getFrame(pages.get(2)).getMinX());
        Assertions.assertTrue(getFrame(pages.get(1)).getMaxX() > getFrame(pages.get(2)).getMinX());
    }

    @Test
    void portsAreNotStackedWithPageTest() throws InvalidConnectionException {
        List<VisualFunctionComponent> components = createChain(6);
        VisualContact inputPort = circuit.getOrCreatePort("in", Contact.IOType.INPUT);
        VisualContact outputPort = circuit.getOrCreatePort("out", Contact.IOType.OUTPUT);
        circuit.connect(inputPort, components.getFirst().getFirstVisualInput());
        circuit.connect(components.getLast().getFirstVisualOutput(), outputPort);
        VisualPage page = createPage(components.toArray(VisualNode[]::new));
        layout();
        Assertions.assertTrue(inputPort.getX() < getFrame(page).getMinX());
        Assertions.assertTrue(outputPort.getX() > getFrame(page).getMaxX());
    }

    @Test
    void componentsWithoutPagesAreNotStackedTest() throws InvalidConnectionException {
        List<VisualFunctionComponent> components = createChain(10);
        layout();
        for (int i = 1; i < components.size(); i++) {
            Assertions.assertTrue(components.get(i - 1).getX() < components.get(i).getX());
        }
    }

    @Test
    void secondLayoutKeepsPagesTest() throws InvalidConnectionException {
        createPages(1, 6, 6, 6, 6, 6, 6);
        layout();
        List<Point2D> positions = getComponentPositions();
        layout();
        Assertions.assertEquals(positions, getComponentPositions());
    }

    @Test
    void commentStaysWithComponentOfItsPageTest() {
        VisualFunctionComponent component = createComponent();
        VisualFunctionComponent otherComponent = createComponent();
        otherComponent.setPosition(new Point2D.Double(0.0, 6.25));
        VisualComment comment = createComment(0.0, 3.6);
        VisualPage page = createPage(component, comment);
        layout();
        Assertions.assertEquals(3.6, comment.getRootSpaceY() - component.getRootSpaceY(), 0.01);
        assertOnlyOwnComponents(page);
    }

    @Test
    void commentOutsidePageStaysWithItsComponentTest() {
        VisualFunctionComponent component = createComponent();
        VisualComment comment = createComment(0.0, 3.5);
        VisualFunctionComponent pageComponent = createComponent();
        pageComponent.setPosition(new Point2D.Double(0.0, 8.0));
        VisualPage page = createPage(pageComponent);
        layout();
        Assertions.assertEquals(3.5, comment.getRootSpaceY() - component.getRootSpaceY(), 0.01);
        Assertions.assertFalse(getFrame(page).intersects(getFrame(comment)));
    }

    @Test
    void titleOfPageMovesCloserTest() {
        VisualFunctionComponent component = createComponent();
        // The body of the component gets its final size
        layout();
        VisualComment above = createComment(component.getX(), -30.0);
        VisualComment right = createComment(component.getX() + 40.0, component.getY());
        createPage(component, above, right);
        layout();
        Assertions.assertEquals(3.0, getFrame(component).getMinY() - getFrame(above).getMaxY(), 0.01);
        Assertions.assertEquals(3.0,
                getFrame(right).getMinX() - component.getFirstVisualOutput().getRootSpaceX(), 0.01);
    }

    @Test
    void nameOfWireFromOtherPageStaysInItsPageTest() throws InvalidConnectionException {
        VisualFunctionComponent driverComponent = createComponent();
        VisualFunctionComponent drivenComponent = createComponent();
        drivenComponent.setPosition(new Point2D.Double(40.0, 0.0));
        circuit.connect(driverComponent.getFirstVisualOutput(), drivenComponent.getFirstVisualInput());
        VisualComment comment = createComment(20.0, 0.0);
        createPage(drivenComponent, comment);
        layout();
        Assertions.assertTrue(getFrame(drivenComponent).getMinX() - getFrame(comment).getMaxX() < 3.0);
    }

    private void layout() {
        new CircuitLayoutCommand().layout(circuit);
        // The frame of a page includes the names of its components, which are updated when drawn
        ModelUtils.refreshBoundingBox(circuit);
    }

    /**
     * Creates chains of components, cut into pages with the given number of components of each chain.
     */
    private List<VisualPage> createPages(int chainCount, int... lengths) throws InvalidConnectionException {
        List<List<VisualFunctionComponent>> chains = new ArrayList<>();
        for (int i = 0; i < chainCount; i++) {
            chains.add(createChain(IntStream.of(lengths).sum()));
        }
        List<VisualPage> result = new ArrayList<>();
        int start = 0;
        for (int length : lengths) {
            int end = start + length;
            List<VisualNode> nodes = new ArrayList<>();
            chains.forEach(chain -> nodes.addAll(chain.subList(end - length, end)));
            result.add(createPage(nodes.toArray(VisualNode[]::new)));
            start = end;
        }
        return result;
    }

    private List<VisualFunctionComponent> createChain(int count) throws InvalidConnectionException {
        List<VisualFunctionComponent> result = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            VisualFunctionComponent component = createComponent();
            // Gates with one input would be placed together with the next component
            component.createContact(Contact.IOType.INPUT);
            if (i > 0) {
                circuit.connect(result.getLast().getFirstVisualOutput(), component.getFirstVisualInput());
            }
            result.add(component);
        }
        return result;
    }

    private VisualFunctionComponent createComponent() {
        VisualFunctionComponent component = circuit.createFunctionComponent(null);
        component.createContact(Contact.IOType.INPUT);
        component.createContact(Contact.IOType.OUTPUT);
        component.setContactsDefaultPosition();
        return component;
    }

    private VisualComment createComment(double x, double y) {
        VisualComment comment = circuit.createVisualComponent(new CommentNode(), VisualComment.class);
        comment.setLabel("note");
        comment.setPosition(new Point2D.Double(x, y));
        return comment;
    }

    private VisualPage createPage(VisualNode... nodes) {
        circuit.select(List.of(nodes));
        return circuit.groupPageSelection();
    }

    private VisualGroup createGroup(VisualNode... nodes) {
        circuit.select(List.of(nodes));
        return circuit.groupSelection();
    }

    private void assertOnlyOwnComponents(VisualPage page) {
        for (VisualFunctionComponent component : circuit.getVisualFunctionComponents()) {
            Assertions.assertEquals(Hierarchy.isDescendant(component, page),
                    getFrame(page).intersects(getFrame(component)));
        }
    }

    private Rectangle2D getFrame(VisualTransformableNode node) {
        // Names are outside the frame
        Rectangle2D frame = (node instanceof VisualPage) || (node instanceof VisualFunctionComponent)
                ? ((VisualComponent) node).getInternalBoundingBoxInLocalSpace() : node.getBoundingBoxInLocalSpace();

        return BoundingBoxHelper.move(frame, node.getRootSpacePosition());
    }

    private List<Point2D> getComponentPositions() {
        return circuit.getVisualFunctionComponents().stream()
                .map(VisualFunctionComponent::getRootSpacePosition)
                .toList();
    }

}
