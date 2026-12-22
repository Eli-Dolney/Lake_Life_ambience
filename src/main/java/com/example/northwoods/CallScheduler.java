package com.example.northwoods;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntSupplier;

/**
 * Counts eligible time and spaces foreground wildlife calls. A short habitat interruption pauses a
 * countdown; only a sustained loss (see {@link #GRACE_TICKS}) starts it over.
 */
public final class CallScheduler {
    /** Ten seconds: long enough to duck underwater or cross a biome corner, short enough to notice travel. */
    public static final int GRACE_TICKS = 200;
    private final Map<String,Integer> remaining = new HashMap<>();
    private final Map<String,Integer> interrupted = new HashMap<>();
    private int foregroundGap;
    public void tick(int ticks) { foregroundGap = Math.max(0,foregroundGap-ticks); }
    public boolean ready(String key, boolean eligible, int elapsedTicks, IntSupplier firstDelay, boolean foreground) {
        if (!eligible) { interrupt(key,elapsedTicks); return false; }
        interrupted.remove(key);
        if (!remaining.containsKey(key)) {
            remaining.put(key,Math.max(1,firstDelay.getAsInt())); return false;
        }
        int next = Math.max(0,remaining.get(key)-elapsedTicks);
        remaining.put(key,next);
        return next==0 && (!foreground || foregroundGap==0);
    }
    /** Everything is ineligible for now (underwater, cave), but the shared gap keeps running. */
    public void interruptAll(int elapsedTicks) {
        for (String key : remaining.keySet().toArray(new String[0])) interrupt(key,elapsedTicks);
    }
    private void interrupt(String key, int elapsedTicks) {
        if (!remaining.containsKey(key)) return;
        if (interrupted.merge(key,elapsedTicks,Integer::sum) >= GRACE_TICKS) { remaining.remove(key); interrupted.remove(key); }
    }
    public void played(String key, int nextDelay, int spacing) {
        remaining.put(key,Math.max(1,nextDelay)); foregroundGap=Math.max(foregroundGap,spacing);
    }
    public int foregroundRemaining() { return foregroundGap; }
    public void reset() { remaining.clear(); interrupted.clear(); foregroundGap=0; }
    /** Counting timers only; interrupted ones are left out. */
    public Map<String,Integer> countdowns() {
        Map<String,Integer> active = new HashMap<>(remaining);
        active.keySet().removeAll(interrupted.keySet());
        return Map.copyOf(active);
    }
}
