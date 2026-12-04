package com.uniapp.server.security;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

// Slows down password guessing. After MAX_FAILURES wrong attempts for the same registration number,
// that number is locked for LOCK_MILLIS.
//
// It is keyed by the registration number that was TYPED, whether or not such an account exists, and it
// treats both cases identically. If only real accounts could lock, the lock message would reveal which
// accounts exist.
//
// The state lives in server memory, so a server restart clears it. One instance is shared by every
// client thread, which is why every method is synchronized.
public class LoginThrottle {

    public static final int MAX_FAILURES = 5;
    public static final long LOCK_MILLIS = 5 * 60_000L;

    // Failures older than this are forgotten, so a few typos spread over a day never add up to a lock.
    private static final long FORGET_AFTER_MILLIS = 15 * 60_000L;
    private static final int CLEANUP_THRESHOLD = 10_000;

    private static class Entry {
        int failures;
        long lastFailure;
        long lockedUntil;
    }

    private final Map<String, Entry> entries = new HashMap<>();

    public static String normalize(String regNo) {
        return regNo == null ? "" : regNo.trim().toUpperCase(Locale.ROOT);
    }

    // Seconds left on a lock, or 0 if this registration number is not locked.
    public synchronized long secondsLeft(String regNo, long now) {
        Entry e = entries.get(normalize(regNo));
        if (e == null || e.lockedUntil <= now) {
            return 0;
        }
        return (e.lockedUntil - now + 999) / 1000;
    }

    // Records one wrong attempt. Returns true if THIS attempt caused the lock.
    public synchronized boolean recordFailure(String regNo, long now) {
        if (entries.size() > CLEANUP_THRESHOLD) {
            removeStale(now);
        }

        Entry e = entries.computeIfAbsent(normalize(regNo), k -> new Entry());

        if (e.lockedUntil > now) {
            return false; // already locked
        }
        if (e.lockedUntil != 0 || now - e.lastFailure > FORGET_AFTER_MILLIS) {
            e.failures = 0; // an old lock has expired, or the earlier failures are stale
            e.lockedUntil = 0;
        }

        e.failures++;
        e.lastFailure = now;

        if (e.failures >= MAX_FAILURES) {
            e.lockedUntil = now + LOCK_MILLIS;
            return true;
        }
        return false;
    }

    public synchronized void recordSuccess(String regNo) {
        entries.remove(normalize(regNo));
    }

    // Keeps memory bounded: someone typing thousands of different reg numbers cannot grow this forever.
    private void removeStale(long now) {
        entries.values().removeIf(e -> e.lockedUntil <= now && now - e.lastFailure > FORGET_AFTER_MILLIS);
    }
}