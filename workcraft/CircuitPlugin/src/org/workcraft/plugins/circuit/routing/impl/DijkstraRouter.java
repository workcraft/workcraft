package org.workcraft.plugins.circuit.routing.impl;

import org.workcraft.plugins.circuit.routing.basic.IndexedPoint;
import org.workcraft.plugins.circuit.routing.basic.PointToVisit;

import java.util.List;
import java.util.PriorityQueue;

public class DijkstraRouter extends AbstractRoutingAlgorithm {

    private static final double START_SCORE = 1.0;
    private static final double INITIAL_EXTRA_COST = 20.0;
    private static final double EXTRA_COST_FACTOR = 4.0;

    private double[][] scores;
    private boolean[][] visited;

    private IndexedPoint[][] sourceCells;

    private RouteTree tree;
    private IndexedPoint destination;

    private double maxCost;
    private boolean isLimited;

    /**
     * Finds the route within a cost limit, which is raised until the route is found. The limit only leaves out the
     * cells that cannot be on a route of that cost, therefore the result is the same as without it.
     */
    @Override
    protected List<IndexedPoint> findPathOrNull(RouteTree tree, IndexedPoint destination) {
        this.tree = tree;
        this.destination = destination;
        double minCost = START_SCORE + analyser.getMinCostToTree(destination.getX(), destination.getY());
        double extraCost = INITIAL_EXTRA_COST;
        maxCost = minCost + extraCost;
        IndexedPoint reachedPoint = solveOrNull();
        while ((reachedPoint == null) && isLimited) {
            extraCost *= EXTRA_COST_FACTOR;
            maxCost = minCost + extraCost;
            reachedPoint = solveOrNull();
        }
        return (reachedPoint == null) ? null : buildPath(tree, reachedPoint, sourceCells);
    }

    /**
     * Returns the reached point of the tree, or null if there is none.
     */
    private IndexedPoint solveOrNull() {
        visited = new boolean[width][height];
        scores = new double[width][height];
        sourceCells = new IndexedPoint[width][height];
        isLimited = false;
        final PriorityQueue<PointToVisit> visitQueue = new PriorityQueue<>();
        visitQueue.add(new PointToVisit(START_SCORE, destination));

        while (!visitQueue.isEmpty()) {
            final PointToVisit visitPoint = visitQueue.poll();
            IndexedPoint point = visitPoint.getLocation();
            if (visited[point.getX()][point.getY()]) {
                continue;
            }
            visited[point.getX()][point.getY()] = true;
            if (tree.contains(point.getX(), point.getY())) {
                totalCost += visitPoint.getScore() - START_SCORE;
                return point;
            }

            IndexedPoint lastPoint = sourceCells[point.getX()][point.getY()];
            if (lastPoint == null) {
                lastPoint = point;
            }

            checkDirection(visitQueue, visitPoint.getScore(), lastPoint, point, 1, 0);
            checkDirection(visitQueue, visitPoint.getScore(), lastPoint, point, -1, 0);
            checkDirection(visitQueue, visitPoint.getScore(), lastPoint, point, 0, 1);
            checkDirection(visitQueue, visitPoint.getScore(), lastPoint, point, 0, -1);
        }
        return null;
    }

    private void checkDirection(PriorityQueue<PointToVisit> visitQueue, double score, IndexedPoint lastPoint,
            IndexedPoint point, int dx, int dy) {

        final int newX = point.getX() + dx;
        final int newY = point.getY() + dy;
        if ((newX < 0) || (newX >= width) || (newY < 0) || (newY >= height) || visited[newX][newY]) {
            return;
        }

        double newScore = score + analyser.getMovementCost(
                lastPoint.getX(), lastPoint.getY(), point.getX(), point.getY(), dx, dy);

        if ((newScore == Double.POSITIVE_INFINITY)
                || ((scores[newX][newY] != 0) && (newScore >= scores[newX][newY]))) {

            return;
        }
        if (newScore + analyser.getMinCostToTree(newX, newY) > maxCost) {
            isLimited = true;
            return;
        }
        scores[newX][newY] = newScore;
        sourceCells[newX][newY] = point;
        visitQueue.add(new PointToVisit(newScore, IndexedPoint.create(newX, newY)));
    }

}
