package com.example.northwoods;

import java.util.*;

/** Connected fire clusters, capped by distance rather than scan order. */
public final class FireGroups {
    private FireGroups() {}
    public record Point(int x,int y,int z) {
        public double distanceSquared(Point p) { return (double)(x-p.x)*(x-p.x)+(double)(y-p.y)*(y-p.y)+(double)(z-p.z)*(z-p.z); }
    }
    private static final int REACH=3;
    public static List<List<Point>> nearest(List<Point> points, Point listener) {
        Set<Point> remaining=new HashSet<>(points);
        List<List<Point>> groups=new ArrayList<>();
        Comparator<Point> order=Comparator.comparingInt(Point::x).thenComparingInt(Point::y).thenComparingInt(Point::z);
        while(!remaining.isEmpty()) {
            List<Point> group=new ArrayList<>(); var queue=new ArrayDeque<Point>();
            Point first=remaining.iterator().next(); remaining.remove(first); queue.add(first);
            while(!queue.isEmpty()) {
                Point point=queue.remove(); group.add(point);
                // Neighbour lookup keeps a burning forest linear; comparing every pair was quadratic.
                for(int dx=-REACH;dx<=REACH;dx++) for(int dy=-REACH;dy<=REACH;dy++) for(int dz=-REACH;dz<=REACH;dz++) {
                    if(dx*dx+dy*dy+dz*dz>REACH*REACH) continue;
                    Point near=new Point(point.x+dx,point.y+dy,point.z+dz);
                    if(remaining.remove(near)) queue.add(near);
                }
            }
            group.sort(order); groups.add(List.copyOf(group));
        }
        groups.sort(Comparator.comparingDouble(g -> g.stream().mapToDouble(p->p.distanceSquared(listener)).min().orElse(Double.MAX_VALUE)));
        return groups.stream().limit(2).toList();
    }
}
