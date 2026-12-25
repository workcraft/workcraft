package org.workcraft.plugins.circuit.routing.basic;

public final class Coordinate implements Comparable<Coordinate> {
    private final boolean accessible;
    private final double value;

    public Coordinate(boolean accessible, double value) {
        this.accessible = accessible;
        this.value = value;
    }

    @Override
    public int hashCode() {
        int prime = 31;
        int result = 1;
        result = prime * result + (isAccessible() ? 1231 : 1237);
        long temp;
        temp = Double.doubleToLongBits(getValue());
        result = prime * result + (int) (temp ^ (temp >>> 32));
        return result;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (obj == null) {
            return false;
        }
        if (getClass() != obj.getClass()) {
            return false;
        }
        final Coordinate other = (Coordinate) obj;
        if (isAccessible() != other.isAccessible()) {
            return false;
        }
        if (Double.doubleToLongBits(getValue()) != Double.doubleToLongBits(other.getValue())) {
            return false;
        }
        return true;
    }

    @Override
    public int compareTo(Coordinate other) {
        return Double.compare(getValue(), other.getValue());
    }

    public boolean isAccessible() {
        return accessible;
    }

    public double getValue() {
        return value;
    }
}
