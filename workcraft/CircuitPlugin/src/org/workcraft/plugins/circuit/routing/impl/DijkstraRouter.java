package org.workcraft.plugins.circuit.routing.impl;

import org.workcraft.plugins.circuit.routing.basic.IndexedPoint;
import org.workcraft.plugins.circuit.routing.basic.PointToVisit;

import java.util.List;
import java.util.PriorityQueue;

/**
 * Searches from the destination for the nearest point of the tree. The cells that promise the lowest total cost are
 * visited first (A* search).
 */
public class DijkstraRouter extends AbstractRoutingAlgorithm {

    private static final double START_SCORE = 1.0;

    private final PriorityQueue<PointToVisit> visitQueue = new PriorityQueue<>();

    private double[][] scores;
    private boolean[][] visited;

    private IndexedPoint[][] sourceCells;

    @Override
    protected List<IndexedPoint> findPathOrNull(RouteTree tree, IndexedPoint destination) {
        visited = new boolean[width][height];
        scores = new double[width][height];
        sourceCells = new IndexedPoint[width][height];
        scores[destination.getX()][destination.getY()] = START_SCORE;
        visitQueue.clear();
        visitQueue.add(new PointToVisit(START_SCORE, destination));

        while (!visitQueue.isEmpty()) {
            IndexedPoint point = visitQueue.poll().getLocation();
            if (visited[point.getX()][point.getY()]) {
                continue;
            }
            visited[point.getX()][point.getY()] = true;
            if (tree.contains(point.getX(), point.getY())) {
                totalCost += scores[point.getX()][point.getY()] - START_SCORE;
                return buildPath(tree, point, sourceCells);
            }

            IndexedPoint lastPoint = sourceCells[point.getX()][point.getY()];
            if (lastPoint == null) {
                lastPoint = point;
            }

            checkDirection(lastPoint, point, 1, 0);
            checkDirection(lastPoint, point, -1, 0);
            checkDirection(lastPoint, point, 0, 1);
            checkDirection(lastPoint, point, 0, -1);
        }
        return null;
    }

    private void checkDirection(IndexedPoint lastPoint, IndexedPoint point, int dx, int dy) {
        final int newX = point.getX() + dx;
        final int newY = point.getY() + dy;
        if ((newX < 0) || (newX >= width) || (newY < 0) || (newY >= height) || visited[newX][newY]) {
            return;
        }

        double newScore = scores[point.getX()][point.getY()] + analyser.getMovementCost(
                lastPoint.getX(), lastPoint.getY(), point.getX(), point.getY(), dx, dy);

        if ((newScore == Double.POSITIVE_INFINITY)
                || ((scores[newX][newY] != 0) && (newScore >= scores[newX][newY]))) {

            return;
        }
        scores[newX][newY] = newScore;
        sourceCells[newX][newY] = point;
        double minTotalScore = newScore + analyser.getMinCostToTree(newX, newY);
        visitQueue.add(new PointToVisit(minTotalScore, IndexedPoint.create(newX, newY)));
    }

}
