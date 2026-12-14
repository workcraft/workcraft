package org.workcraft.plugins.policy;

import org.workcraft.annotations.DisplayName;
import org.workcraft.annotations.ShortName;
import org.workcraft.dom.Node;
import org.workcraft.dom.math.MathNode;
import org.workcraft.dom.visual.*;
import org.workcraft.dom.visual.connections.VisualConnection;
import org.workcraft.gui.properties.ModelProperties;
import org.workcraft.gui.properties.PropertyDeclaration;
import org.workcraft.gui.properties.PropertyDescriptor;
import org.workcraft.gui.tools.CommentGeneratorTool;
import org.workcraft.plugins.petri.VisualPetri;
import org.workcraft.plugins.petri.tools.PetriConnectionTool;
import org.workcraft.plugins.petri.tools.PlaceGeneratorTool;
import org.workcraft.plugins.petri.tools.PetriReadArcConnectionTool;
import org.workcraft.plugins.policy.observers.SpanningTreeInvalidator;
import org.workcraft.plugins.policy.tools.BundledTransitionGeneratorTool;
import org.workcraft.plugins.policy.tools.PolicySelectionTool;
import org.workcraft.plugins.policy.tools.PolicySimulationTool;
import org.workcraft.shared.ColorGenerator;
import org.workcraft.utils.ColorUtils;
import org.workcraft.utils.Hierarchy;

import java.awt.*;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

@DisplayName ("Policy Net")
@ShortName("policy")
public class VisualPolicy extends VisualPetri {

    private final ColorGenerator bundleColorGenerator = new ColorGenerator(ColorUtils.getHsbPalette(
            new float[]{0.05f, 0.15f, 0.25f, 0.35f, 0.45f, 0.55f, 0.65f, 0.75f, 0.85f, 0.95f},
            new float[]{0.50f}, new float[]{0.9f, 0.7f, 0.5f}));

    public VisualPolicy(Policy model) {
        this(model, null);
    }

    public VisualPolicy(Policy model, VisualGroup root) {
        super(model, root == null ? new VisualLocality((Locality) model.getRoot()) : root);
        new SpanningTreeInvalidator(this).attach(getRoot());
    }

    @Override
    public void registerGraphEditorTools() {
        addGraphEditorTool(new PolicySelectionTool());
        addGraphEditorTool(new CommentGeneratorTool());
        addGraphEditorTool(new PetriConnectionTool());
        addGraphEditorTool(new PetriReadArcConnectionTool());
        addGraphEditorTool(new PlaceGeneratorTool());
        addGraphEditorTool(new BundledTransitionGeneratorTool());
        addGraphEditorTool(new PolicySimulationTool());
    }

    @Override
    public Policy getMathModel() {
        return (Policy) super.getMathModel();
    }

    @Override
    public VisualGroup groupSelection() {
        ArrayList<VisualNode> selected = new ArrayList<>();
        ArrayList<MathNode> refSelected = new ArrayList<>();
        for (VisualNode node : SelectionHelper.getOrderedCurrentLevelSelection(this)) {
            if (node instanceof VisualTransformableNode) {
                selected.add(node);
                if (node instanceof VisualComponent) {
                    refSelected.add(((VisualComponent) node).getReferencedComponent());
                } else if (node instanceof VisualLocality) {
                    refSelected.add(((VisualLocality) node).getLocality());
                }
            }
        }
        VisualLocality newLocality = null;
        if (!selected.isEmpty()) {
            VisualLocality curLocality = (VisualLocality) getCurrentLevel();
            newLocality = new VisualLocality(getMathModel().createLocality(refSelected, curLocality.getLocality()));
            curLocality.add(newLocality);
            createMissingVisualBundles();
            curLocality.reparent(selected, newLocality);

            ArrayList<VisualNode> connectionsToLocality = new ArrayList<>();
            for (VisualConnection connection : Hierarchy.getChildrenOfType(curLocality, VisualConnection.class)) {
                if (Hierarchy.isDescendant(connection.getFirst(), newLocality) && Hierarchy.isDescendant(connection.getSecond(), newLocality)) {
                    connectionsToLocality.add(connection);
                }
            }
            curLocality.reparent(connectionsToLocality, newLocality);
            select(newLocality);
        }
        return newLocality;
    }

    @Override
    public void ungroupSelection() {
        int count = 0;
        for (VisualNode node : SelectionHelper.getOrderedCurrentLevelSelection(this)) {
            if (node instanceof VisualLocality) {
                count++;
            }
        }
        if (count == 1) {
            ArrayList<VisualNode> toSelect = new ArrayList<>();
            Collection<MathNode> mathNodes = new ArrayList<>();
            for (VisualNode node : SelectionHelper.getOrderedCurrentLevelSelection(this)) {
                if (node instanceof VisualLocality locality) {
                    toSelect.addAll(locality.unGroup());
                    for (Node child : locality.getLocality().getChildren()) {
                        mathNodes.add((MathNode) child);
                    }
                    locality.getLocality().reparent(mathNodes, ((VisualLocality) getCurrentLevel()).getLocality());
                    getMathModel().remove(locality.getLocality());
                    getCurrentLevel().remove(locality);
                } else {
                    toSelect.add(node);
                }
            }
            select(toSelect);
        }
    }

    public Collection<VisualBundledTransition> getVisualBundledTransitions() {
        return Hierarchy.getDescendantsOfType(getRoot(), VisualBundledTransition.class);
    }

    public Collection<VisualBundle> getVisualBundles() {
        return Hierarchy.getDescendantsOfType(getRoot(), VisualBundle.class);
    }

    public Collection<VisualLocality> getVisualLocalities() {
        return Hierarchy.getDescendantsOfType(getRoot(), VisualLocality.class);
    }

    public VisualBundle createVisualBundle() {
        return createVisualBundle(getMathModel().createBundle());
    }

    private VisualBundle createVisualBundle(Bundle bundle) {
        VisualBundle visualBundle = new VisualBundle(bundle);
        getRoot().add(visualBundle);
        visualBundle.setColor(bundleColorGenerator.updateColor());
        return visualBundle;
    }

    // Creating a locality splits bundles in the math model only
    private void createMissingVisualBundles() {
        Set<Bundle> bundles = new HashSet<>(getMathModel().getBundles());
        for (VisualBundle visualBundle : getVisualBundles()) {
            bundles.remove(visualBundle.getReferencedBundle());
        }
        for (Bundle bundle : bundles) {
            createVisualBundle(bundle);
        }
    }

    public VisualBundle createVisualBundle(String name) {
        VisualBundle b = createVisualBundle();
        getMathModel().setName(b.getReferencedBundle(), name);
        return b;
    }

    public void bundleTransitions(Collection<VisualBundledTransition> transitions) {
        if (transitions != null && !transitions.isEmpty()) {
            VisualBundle bundle = createVisualBundle();
            for (VisualBundledTransition t: transitions) {
                bundle.getReferencedBundle().add(t.getReferencedComponent());
            }
        }
    }

    public void unbundleTransitions(Collection<VisualBundledTransition> transitions) {
        for (VisualBundledTransition t: transitions) {
            getMathModel().unbundleTransition(t.getReferencedComponent());
        }
        for (VisualBundle b: getVisualBundles()) {
            if (b.getReferencedBundle().isEmpty()) {
                getRoot().remove(b);
            }
        }
    }

    public String getBundlesOfTransitionAsString(VisualBundledTransition t) {
        StringBuilder result = new StringBuilder();
        for (VisualBundle b: getBundlesOfTransition(t)) {
            if (!result.isEmpty()) {
                result.append(", ");
            }
            result.append(getMathModel().getName(b.getReferencedBundle()));
        }
        return result.toString();
    }

    public void setBundlesOfTransitionAsString(VisualBundledTransition t, String s) {
        for (Bundle b: getMathModel().getBundles()) {
            b.remove(t.getReferencedComponent());
        }
        for (String ref : s.replaceAll("\\s", "").split(",")) {
            Node node = getMathModel().getNodeByReference(ref);
            if (node == null) {
                node = createVisualBundle(ref).getReferencedBundle();
            }
            if (node instanceof Bundle) {
                ((Bundle) node).add(t.getReferencedComponent());
            }
        }
        for (VisualBundle b: getVisualBundles()) {
            if (b.getReferencedBundle().isEmpty()) {
                getRoot().remove(b);
            }
        }
    }

    public String getTransitionsOfBundleAsString(VisualBundle b) {
        StringBuilder result = new StringBuilder();
        for (VisualBundledTransition t: getTransitionsOfBundle(b)) {
            if (!result.isEmpty()) {
                result.append(", ");
            }
            result.append(getMathModel().getName(t.getReferencedComponent()));
        }
        return result.toString();
    }

    public void setTransitionsOfBundleAsString(VisualBundle vb, String s) {
        Bundle b = vb.getReferencedBundle();
        for (BundledTransition t: new ArrayList<>(b.getTransitions())) {
            b.remove(t);
        }
        for (String ref : s.replaceAll("\\s", "").split(",")) {
            Node node = getMathModel().getNodeByReference(ref);
            if (node instanceof BundledTransition) {
                b.add((BundledTransition) node);
            }
        }
    }

    public Collection<VisualBundle> getBundlesOfTransition(VisualBundledTransition t) {
        Collection<VisualBundle> result = new HashSet<>();
        if (t != null) {
            for (VisualBundle b: getVisualBundles()) {
                if (b.getReferencedBundle().contains(t.getReferencedComponent())) {
                    result.add(b);
                }
            }
        }
        return result;
    }

    public Collection<VisualBundledTransition> getTransitionsOfBundle(VisualBundle b) {
        Collection<VisualBundledTransition> result = new HashSet<>();
        for (VisualBundledTransition t: getVisualBundledTransitions()) {
            if (b.getReferencedBundle().contains(t.getReferencedComponent())) {
                result.add(t);
            }
        }
        return result;
    }

    @Override
    public ModelProperties getProperties(VisualNode node) {
        ModelProperties properties = super.getProperties(node);
        if (node == null) {
            for (VisualBundle bundle: getVisualBundles()) {
                properties.add(getBundleNameProperty(bundle));
                properties.add(getBundleColorProperty(bundle));
                properties.add(getTransitionsOfBundleProperty(bundle));
            }
        } else if (node instanceof VisualBundledTransition transition) {
            properties.add(getBundlesOfTransitionProperty(transition));
        }
        return properties;
    }

    private PropertyDescriptor<?> getBundleNameProperty(VisualBundle bundle) {
        return new PropertyDeclaration<>(String.class,
                getMathModel().getName(bundle.getReferencedBundle()) + " name",
                value -> getMathModel().setName(bundle.getReferencedBundle(), value),
                () -> getMathModel().getName(bundle.getReferencedBundle()));
    }

    private PropertyDescriptor<?> getBundleColorProperty(VisualBundle bundle) {
        return new PropertyDeclaration<>(Color.class,
                getMathModel().getName(bundle.getReferencedBundle()) + " color",
                bundle::setColor, bundle::getColor);
    }

    private PropertyDescriptor<?> getTransitionsOfBundleProperty(VisualBundle bundle) {
        return new PropertyDeclaration<>(String.class,
                getMathModel().getName(bundle.getReferencedBundle()) + " transitions",
                value -> setTransitionsOfBundleAsString(bundle, value),
                () -> getTransitionsOfBundleAsString(bundle));
    }

    private PropertyDescriptor<?> getBundlesOfTransitionProperty(VisualBundledTransition transition) {
        return new PropertyDeclaration<>(String.class, "Bundles",
                value -> setBundlesOfTransitionAsString(transition, value),
                () -> getBundlesOfTransitionAsString(transition));
    }

}
