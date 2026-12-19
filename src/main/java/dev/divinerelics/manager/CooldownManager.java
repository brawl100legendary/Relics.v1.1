package dev.divinerelics.manager;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class CooldownManager {

    private final Map<UUID, Map<String, Long>> cooldowns = new ConcurrentHashMap<>();
    private final Map<UUID, List<Long>> divineCharges = new ConcurrentHashMap<>();
    private final Map<UUID, Long> abilityLocks = new ConcurrentHashMap<>();

    public boolean tryAcquireAbilityLock(UUID playerId, long lockDurationMs) {
        long now = System.currentTimeMillis();
        long until = abilityLocks.getOrDefault(playerId, 0L);
        if (now < until) {
            return false;
        }
        abilityLocks.put(playerId, now + lockDurationMs);
        return true;
    }

    public long getRemainingMillis(UUID playerId, String key) {
        Map<String, Long> map = cooldowns.get(playerId);
        if (map == null) return 0L;
        long end = map.getOrDefault(key, 0L);
        return Math.max(0L, end - System.currentTimeMillis());
    }

    public boolean isOnCooldown(UUID playerId, String key) {
        return getRemainingMillis(playerId, key) > 0L;
    }

    public void setCooldown(UUID playerId, String key, double seconds) {
        long end = System.currentTimeMillis() + Math.round(seconds * 1000.0);
        cooldowns.computeIfAbsent(playerId, k -> new ConcurrentHashMap<>()).put(key, end);
    }

    public int getAvailableCharges(UUID playerId, int maxCharges) {
        List<Long> expiries = divineCharges.computeIfAbsent(playerId, k -> new ArrayList<>());
        synchronized (expiries) {
            prune(expiries);
            return Math.max(0, maxCharges - expiries.size());
        }
    }

    public boolean consumeCharge(UUID playerId, int maxCharges, int cooldownSeconds) {
        List<Long> expiries = divineCharges.computeIfAbsent(playerId, k -> new ArrayList<>());
        synchronized (expiries) {
            prune(expiries);
            if (expiries.size() >= maxCharges) {
                return false;
            }
            expiries.add(System.currentTimeMillis() + (cooldownSeconds * 1000L));
            return true;
        }
    }

    public long getNextChargeReadyMillis(UUID playerId) {
        List<Long> expiries = divineCharges.get(playerId);
        if (expiries == null) return 0L;
        synchronized (expiries) {
            prune(expiries);
            if (expiries.isEmpty()) return 0L;
            long earliest = Long.MAX_VALUE;
            for (long t : expiries) {
                if (t < earliest) earliest = t;
            }
            return Math.max(0L, earliest - System.currentTimeMillis());
        }
    }

    private void prune(List<Long> expiries) {
        long now = System.currentTimeMillis();
        Iterator<Long> it = expiries.iterator();
        while (it.hasNext()) {
            if (it.next() <= now) {
                it.remove();
            }
        }
    }

    public void clearAll(UUID playerId) {
        cooldowns.remove(playerId);
        divineCharges.remove(playerId);
        abilityLocks.remove(playerId);
    }
}
