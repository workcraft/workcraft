package org.workcraft.plugins.circuit.observers;

import org.workcraft.dom.Node;
import org.workcraft.dom.math.MathConnection;
import org.workcraft.dom.math.MathNode;
import org.workcraft.exceptions.ArgumentException;
import org.workcraft.observation.*;
import org.workcraft.plugins.circuit.Circuit;
import org.workcraft.plugins.circuit.Contact;
import org.workcraft.plugins.circuit.FunctionComponent;
import org.workcraft.plugins.circuit.FunctionContact;
import org.workcraft.plugins.circuit.utils.CircuitUtils;
import org.workcraft.plugins.circuit.utils.GateUtils;
import org.workcraft.plugins.circuit.utils.StructureUtils;
import org.workcraft.plugins.circuit.utils.ZeroDelayUtils;

import java.util.Collections;

public class ZeroDelayConsistencySupervisor extends StateSupervisor {

    private final Circuit circuit;

    public ZeroDelayConsistencySupervisor(Circuit circuit) {
        this.circuit = circuit;
    }

    @Override
    public void handleEvent(StateEvent e) {
        if (e instanceof PropertyChangedEvent pce) {
            Object sender = e.getSender();
            String propertyName = pce.getPropertyName();
            if ((sender instanceof FunctionComponent)
                    && propertyName.equals(FunctionComponent.PROPERTY_IS_ZERO_DELAY)) {

                handleZeroDelayChange((FunctionComponent) sender);
            }
            if ((sender instanceof FunctionComponent)
                    && propertyName.equals(FunctionComponent.PROPERTY_AVOID_INIT)) {

                handleAvoidInitChange((FunctionComponent) sender);
            }
            if ((sender instanceof Contact contact)
                    && propertyName.equals(Contact.PROPERTY_INIT_TO_ONE)) {

                handleInitToOneChange(contact);
            }
            if ((sender instanceof FunctionContact contact)
                    && propertyName.equals(FunctionContact.PROPERTY_FUNCTION)) {

                handleFunctionChange(contact);
            }
        }
    }

    private void handleZeroDelayChange(FunctionComponent component) {
        if (component.getIsZeroDelay()) {
            String componentRef = circuit.getComponentReference(component);
            String messagePrefix = "Component '" + componentRef + "' cannot be zero delay because ";
            if (!component.isInverter() && !component.isBuffer()) {
                component.setIsZeroDelay(false);
                throw new ArgumentException(messagePrefix + "it is neither inverters nor buffers.");
            }
            if (StructureUtils.hasSelfLoop(circuit, component)) {
                component.setIsZeroDelay(false);
                throw new ArgumentException(messagePrefix + "has self-loop.");
            }
            if (ZeroDelayUtils.hasAdjacentOtherZeroDelayComponent(circuit, component)) {
                component.setIsZeroDelay(false);
                throw new ArgumentException(messagePrefix + "it is connected to another zero delay component.");
            }
            if (ZeroDelayUtils.hasDrivenHierarchicalComponent(circuit, component)) {
                component.setIsZeroDelay(false);
                throw new ArgumentException(messagePrefix + "it drives hierarchical component.");
            }
            if (!StructureUtils.getPostsetPorts(circuit, component).isEmpty()) {
                component.setIsZeroDelay(false);
                throw new ArgumentException(messagePrefix + "it drives output port.");
            }
            if (CircuitUtils.findDriven(circuit, component.getGateOutput(), false).size() > 1) {
                component.setIsZeroDelay(false);
                throw new ArgumentException(messagePrefix + "it has fork at its output.");
            }
            for (Contact contact : component.getOutputs()) {
                // Zero delay component cannot be ForceInit or PathBreaker
                contact.setForcedInit(false);
                contact.setPathBreaker(false);
            }
            updateInitialState(component);
        }
    }

    private void handleAvoidInitChange(FunctionComponent component) {
        if (component.getAvoidInit()) {
            for (Contact contact : component.getOutputs()) {
                contact.setForcedInit(false);
            }
        }
    }

    // The model's connection tracker may get this event after this supervisor, so the changed connection
    // is taken from the event rather than looked up in the model
    @Override
    public void handleHierarchyEvent(HierarchyEvent e) {
        for (Node node : e.getAffectedNodes()) {
            if (node instanceof MathConnection connection) {
                if (e instanceof NodesAddedEvent) {
                    Contact driver = CircuitUtils.findDriver(circuit, connection.getFirst(), false);
                    if (driver != null) {
                        updateZeroDelayInputState(connection.getSecond(), driver.getInitToOne());
                    }
                } else if (e instanceof NodesDeletedEvent) {
                    updateZeroDelayInputState(connection.getSecond(), null);
                }
            }
        }
    }

    // A null state means the input is now undriven and keeps its own stored state
    private void updateZeroDelayInputState(MathNode node, Boolean state) {
        for (Contact driven : CircuitUtils.findDriven(circuit, node, false)) {
            if ((driven.getParent() instanceof FunctionComponent component) && component.getIsZeroDelay()
                    && (component.getGateOutput() != null)) {

                boolean inputState = (state == null) ? driven.getInitToOne() : state;
                component.getGateOutput().setInitToOne(component.isInverter() != inputState);
            }
        }
    }

    private void handleFunctionChange(FunctionContact contact) {
        if ((contact.getParent() instanceof FunctionComponent component) && component.getIsZeroDelay()) {
            updateInitialState(component);
        }
    }

    private void handleInitToOneChange(Contact contact) {
        if (contact.isDriver()) {
            for (Contact driven : CircuitUtils.findDriven(circuit, contact, false)) {
                if ((driven.getParent() instanceof FunctionComponent component) && component.getIsZeroDelay()) {
                    updateInitialState(component);
                }
            }
        }
    }

    // The output of a zero delay component follows its driver, so keep its stored state in sync
    private void updateInitialState(FunctionComponent component) {
        FunctionContact output = component.getGateOutput();
        if (output != null) {
            GateUtils.propagateInitialState(circuit, component, Collections.singleton(output));
        }
    }

}
